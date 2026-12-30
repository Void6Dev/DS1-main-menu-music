package com.void2.simplemusicplayer.download;

import com.sun.net.httpserver.HttpServer;
import com.void2.simplemusicplayer.Await;
import com.void2.simplemusicplayer.download.DownloadException.Reason;
import com.void2.simplemusicplayer.download.DownloadStatus.Phase;
import com.void2.simplemusicplayer.library.MusicPaths;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class DownloadServiceTest {
    private static final ImportOptions OPTIONS = new ImportOptions(AudioQuality.NORMAL, false, CoverStyle.LARGE_PIXELS, true, true);

    @TempDir
    Path root;
    @TempDir
    Path fakeTools;

    private final List<Path> completed = new CopyOnWriteArrayList<>();
    private final Map<String, List<Path>> playlists = new ConcurrentHashMap<>();
    private final Map<String, String> icons = new ConcurrentHashMap<>();
    private final Map<ExternalTool, String> configuredTools = new ConcurrentHashMap<>(Map.of(ExternalTool.YT_DLP, "", ExternalTool.FFMPEG, ""));
    private final AtomicInteger requests = new AtomicInteger();
    private final CountDownLatch release = new CountDownLatch(1);
    private MusicPaths paths;
    private HttpServer server;
    private DownloadService service;

    @BeforeEach
    void start() throws IOException {
        paths = new MusicPaths(root);
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.setExecutor(Executors.newCachedThreadPool());
        respond("/tone.ogg", toneBytes());
        respond("/page.ogg", "<html>".getBytes());
        server.createContext("/slow.ogg", exchange -> {
            exchange.sendResponseHeaders(200, 1000);
            exchange.getResponseBody().write(new byte[10]);
            exchange.getResponseBody().flush();
            try {
                release.await();
            } catch (InterruptedException ignored) {
                // The server is shutting down.
            }
            exchange.close();
        });
        server.createContext("/huge.ogg", exchange -> {
            exchange.sendResponseHeaders(200, 5L << 30);
            exchange.getResponseBody().write(new byte[1000]);
            exchange.getResponseBody().flush();
            exchange.close();
        });
        server.start();
        service = new DownloadService(paths, new ToolManager(paths.tools(), configuredTools::get), new DownloadService.Listener() {
            @Override
            public void onTrack(Path file) {
                completed.add(file);
            }

            @Override
            public void onPlaylistFound(RemotePlaylist playlist) {
                // The tests ask the service.
            }

            @Override
            public void onPlaylist(String name, List<Path> files, String icon) {
                icons.put(name, icon);
                playlists.put(name, files);
            }
        }, link("/").uri());
    }

    @AfterEach
    void stop() {
        service.close();
        release.countDown();
        server.stop(0);
    }

    private void respond(String path, byte[] body) {
        server.createContext(path, exchange -> {
            requests.incrementAndGet();
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
    }

    private MediaLink link(String path) {
        return MediaLink.parse("http://127.0.0.1:" + server.getAddress().getPort() + path).orElseThrow();
    }

    private static byte[] toneBytes() throws IOException {
        try (InputStream stream = Objects.requireNonNull(DownloadServiceTest.class.getResourceAsStream("/audio/tone.ogg"))) {
            return stream.readAllBytes();
        }
    }

    private List<String> savedFiles() throws IOException {
        try (Stream<Path> files = Files.walk(root)) {
            return files.filter(Files::isRegularFile).map(file -> root.relativize(file).toString()).sorted().toList();
        }
    }

    private String title(Path audio) {
        try {
            return Files.readString(paths.titleFile(audio));
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private void expectFailure(String path, Reason reason) throws IOException {
        service.start(link(path), OPTIONS);
        Await.until("it fails", () -> service.status().phase() == Phase.FAILED);
        assertEquals(reason, service.status().failure().reason());
        assertTrue(completed.isEmpty());
        assertEquals(List.of(), savedFiles(), "nothing is left behind");
        assertFalse(Files.exists(paths.temp()));
    }

    @Test
    void downloadsAFileOnce() {
        assertTrue(service.missingTools(link("/tone.ogg")).isEmpty(), "plain files need no tools");
        service.start(link("/tone.ogg"), OPTIONS);
        Await.until("it completes", () -> completed.size() == 1);
        assertEquals(Phase.DONE, service.status().phase());
        assertEquals("tone", title(completed.get(0)));
        assertFalse(Files.exists(paths.temp()));

        service.start(link("/tone.ogg"), OPTIONS);
        Await.until("the file is found again", () -> completed.size() == 2);
        assertEquals(completed.get(0), completed.get(1));
        assertEquals(1, requests.get());
    }

    @Test
    void explainsFailures() throws IOException {
        expectFailure("/missing.ogg", Reason.NETWORK);
        expectFailure("/page.ogg", Reason.NOT_AUDIO);
        expectFailure("/huge.ogg", Reason.TOO_LARGE);
    }

    @Test
    void newDownloadReplacesTheRunningOne() {
        service.start(link("/slow.ogg"), OPTIONS);
        Await.until("it is running", () -> service.status().phase() == Phase.DOWNLOADING);
        service.start(link("/tone.ogg"), OPTIONS);
        Await.until("the second one completes", () -> completed.size() == 1);
        assertEquals("tone", title(completed.get(0)));

        service.start(link("/slow.ogg"), OPTIONS);
        Await.until("it is running", () -> service.status().phase() == Phase.DOWNLOADING);
        service.cancel();
        assertEquals(Phase.CANCELLED, service.status().phase());
        service.dismiss();
        assertEquals(DownloadStatus.IDLE, service.status());
        Await.until("it is cleaned up", () -> !Files.exists(paths.temp()));
    }

    /**
     * Stands in for yt-dlp: lists three videos, one of which is blocked, finds two for every search, and "downloads" a
     * tone with a cover.
     */
    private void installFakeTools() throws IOException {
        Path tone = Files.write(fakeTools.resolve("tone.ogg"), toneBytes());
        Path cover = picture(fakeTools.resolve("cover.png"), 128, 72, Color.RED);
        Path log = fakeTools.resolve("log");
        Path needed = Files.writeString(fakeTools.resolve("needed"), "3");
        Path ytDlp = Files.writeString(fakeTools.resolve("yt-dlp"), """
                #!/bin/sh
                for last; do :; done
                echo "$last" >> "%s"
                case "$*" in
                *ytsearch*)
                    echo 'smp-info {"title": "My Song (Live)", "url": "https://www.youtube.com/watch?v=liveliveliv", "duration": 200, "channel": "Band"}'
                    echo 'smp-info {"title": "My Song", "url": "https://www.youtube.com/watch?v=studiostudi", "duration": 201, "channel": "Band"}' ;;
                *--flat-playlist*)
                    for id in aaaaaaaaaaa blocked0000 ccccccccccc; do
                        echo "smp-info {\\"title\\": \\"Song $id\\", \\"url\\": \\"https://www.youtube.com/watch?v=$id\\", \\"duration\\": 61.5, \\"channel\\": \\"Band\\"}"
                    done
                    echo 'smp-info {"title": "[Private video]", "url": "https://www.youtube.com/watch?v=private0000"}'
                    echo 'smp-playlist {"title": "Mix", "thumbnails": [{"url": "small.jpg"}, {"url": "%s"}]}' ;;
                *refused0000*) echo "ERROR: HTTP Error 403: Forbidden"
                    [ $(grep -c refused0000 "%s") -ge "$(cat "%s")" ] && cp "%s" audio.ogg ;;
                *blocked0000*) echo "ERROR: Blocked in your country"; exit 1 ;;
                *)
                    echo "smp-info {\\"title\\": \\"Song ${last#*=}\\", \\"artists\\": [\\"Band\\", \\"Guest\\"]}"
                    echo "smp-progress 100%%"
                    cp "%s" audio.ogg && cp "%s" audio.png ;;
                esac
                """.formatted(log, link("/list.png").uri(), log, needed, tone, tone, cover));
        assertTrue(ytDlp.toFile().setExecutable(true));
        configuredTools.put(ExternalTool.YT_DLP, ytDlp.toString());
        configuredTools.put(ExternalTool.FFMPEG, ytDlp.toString());
        respond("/list.png", Files.readAllBytes(picture(fakeTools.resolve("list.png"), 100, 100, Color.GREEN)));
    }

    private static Path picture(Path file, int width, int height, Color color) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(color);
        graphics.fillRect(0, 0, width, height);
        graphics.dispose();
        ImageIO.write(image, "png", file.toFile());
        return file;
    }

    private void assertPicture(Path file, int size, Color color) throws IOException {
        BufferedImage image = ImageIO.read(file.toFile());
        assertEquals(size, image.getWidth());
        assertEquals(size, image.getHeight());
        assertEquals(color.getRGB(), image.getRGB(size / 2, size / 2));
    }

    private RemotePlaylist read(MediaLink link) {
        service.start(link, OPTIONS);
        Await.until("the tracks are known", () -> service.foundPlaylist().isPresent());
        return service.foundPlaylist().orElseThrow();
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void downloadsAPageWithItsTitleAndCover() throws IOException {
        installFakeTools();
        service.start(MediaLink.parse("https://www.youtube.com/watch?v=aaaaaaaaaaa").orElseThrow(), OPTIONS);
        Await.until("it completes", () -> completed.size() == 1);
        assertEquals(List.of("aaaaaaaaaaa.ogg", "aaaaaaaaaaa.title", "previews/aaaaaaaaaaa.png"), savedFiles());
        assertEquals("Band, Guest - Song aaaaaaaaaaa", title(completed.get(0)));
        assertPicture(root.resolve("previews/aaaaaaaaaaa.png"), 24, Color.RED);
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void triesAgainWhenYouTubeRefuses() throws IOException {
        installFakeTools();
        MediaLink refused = MediaLink.parse("https://www.youtube.com/watch?v=refused0000").orElseThrow();
        service.start(refused, OPTIONS);
        Await.until("it completes", () -> completed.size() == 1);
        assertEquals(3, Files.readAllLines(fakeTools.resolve("log")).size());

        Files.delete(completed.get(0));
        Files.delete(fakeTools.resolve("log"));
        Files.writeString(fakeTools.resolve("needed"), "4");
        service.start(refused, OPTIONS);
        Await.until("it gives up", () -> service.status().phase() == Phase.FAILED);
        assertEquals(3, Files.readAllLines(fakeTools.resolve("log")).size());
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void followsTheOptions() throws IOException {
        installFakeTools();
        service.start(MediaLink.parse("https://www.youtube.com/watch?v=aaaaaaaaaaa").orElseThrow(),
                new ImportOptions(AudioQuality.HIGH, false, CoverStyle.NONE, false, false));
        Await.until("it completes", () -> completed.size() == 1);
        assertEquals(List.of("aaaaaaaaaaa.ogg", "aaaaaaaaaaa.title"), savedFiles());
        assertEquals("Song aaaaaaaaaaa", title(completed.get(0)));
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void importsOnlyTheChosenTracksOfAPlaylist() throws IOException {
        installFakeTools();
        RemotePlaylist found = read(MediaLink.parse("https://www.youtube.com/playlist?list=PL1").orElseThrow());
        assertEquals("Mix", found.name());
        assertEquals(List.of("Song aaaaaaaaaaa", "Song blocked0000", "Song ccccccccccc"),
                found.tracks().stream().map(RemoteTrack::title).toList(), "without the private video");
        assertEquals(61.5, found.tracks().get(0).seconds());
        assertEquals(List.of(), savedFiles(), "nothing is downloaded before the choice");
        assertFalse(service.isSaved(found.tracks().get(0)));

        service.importTracks(found, found.tracks().subList(1, 3), "My mix", OPTIONS);
        Await.until("it completes", () -> !playlists.isEmpty());
        assertEquals(List.of(root.resolve("ccccccccccc.ogg")), playlists.get("My mix"));
        assertEquals("Band, Guest - Song ccccccccccc", title(root.resolve("ccccccccccc.ogg")));
        assertEquals(new DownloadStatus.Batch("My mix", 2, 2, List.of("Song blocked0000")), service.status().batch());
        assertEquals(1, service.status().batch().saved());
        assertEquals(Phase.DONE, service.status().phase());
        assertTrue(completed.isEmpty(), "an import does not start playing");
        assertTrue(service.isSaved(found.tracks().get(found.tracks().size() - 1)));
        assertPicture(paths.playlistIcons().resolve(icons.get("My mix")), 48, Color.GREEN);
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void forgetsAPlaylistThatIsNotWanted() throws IOException {
        installFakeTools();
        read(MediaLink.parse("https://www.youtube.com/playlist?list=PL1").orElseThrow());
        service.dismiss();
        assertTrue(service.foundPlaylist().isEmpty());
        assertEquals(DownloadStatus.IDLE, service.status());
    }

    // ---- Spotify ----

    private static final String TRACK = "1111111111111111111111";
    private static final String LIST = "2222222222222222222222";

    private void respondLikeSpotify(String path, String pageProps) {
        String page = "<html><script id=\"__NEXT_DATA__\" type=\"application/json\">{\"props\":{\"pageProps\":" + pageProps + "}}</script></html>";
        respond("/embed" + path, page.getBytes(StandardCharsets.UTF_8));
    }

    private String look(String picture) {
        return "\"visualIdentity\":{\"image\":[{\"url\":\"" + link("/huge.png").uri() + "\",\"maxWidth\":640},{\"url\":\"" + link(picture).uri()
                + "\",\"maxWidth\":300},{\"url\":\"" + link("/tiny.png").uri() + "\",\"maxWidth\":64}]}";
    }

    private void prepareSpotify() throws IOException {
        installFakeTools();
        respond("/album.png", Files.readAllBytes(picture(fakeTools.resolve("album.png"), 300, 300, Color.BLUE)));
        respondLikeSpotify("/track/" + TRACK, "{\"state\":{\"data\":{\"entity\":{\"name\":\"My Song\",\"artists\":[{\"name\":\"Band\"},{\"name\":\"Guest\"}],"
                + "\"duration\":201000," + look("/album.png") + "}}}}");
        respondLikeSpotify("/playlist/" + LIST, "{\"state\":{\"data\":{\"entity\":{\"name\":\"Road\",\"trackList\":["
                + "{\"uri\":\"spotify:track:" + TRACK + "\",\"title\":\"My Song\",\"subtitle\":\"Band,\u00a0Guest\",\"duration\":201000},"
                + "{\"uri\":\"spotify:episode:3333333333333333333333\",\"title\":\"A talk\",\"subtitle\":\"Someone\",\"duration\":1},"
                + "{\"uri\":\"spotify:track:4444444444444444444444\",\"title\":\"Unknown thing\",\"subtitle\":\"Nobody\",\"duration\":100000}],"
                + look("/list.png") + "}}}}");
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void takesASpotifySongFromYouTube() throws IOException {
        prepareSpotify();
        service.start(MediaLink.parse("https://open.spotify.com/intl-de/track/" + TRACK + "?si=1").orElseThrow(), OPTIONS);
        Await.until("it completes", () -> completed.size() == 1);
        assertEquals(List.of(TRACK + ".ogg", TRACK + ".title", "previews/" + TRACK + ".png"), savedFiles());
        assertEquals("Band, Guest - My Song", title(completed.get(0)));
        assertPicture(root.resolve("previews/" + TRACK + ".png"), 24, Color.BLUE);
        assertEquals(List.of("ytsearch8:Band - My Song", "https://www.youtube.com/watch?v=studiostudi"),
                Files.readAllLines(fakeTools.resolve("log")), "the studio recording, not the concert");
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void importsASpotifyPlaylist() throws IOException {
        prepareSpotify();
        RemotePlaylist found = read(MediaLink.parse("spotify:playlist:" + LIST).orElseThrow());
        assertEquals("Road", found.name());
        assertTrue(found.complete());
        assertEquals(List.of("My Song", "Unknown thing"), found.tracks().stream().map(RemoteTrack::title).toList());
        assertEquals("Band, Guest", found.tracks().get(0).author());
        assertEquals(201, found.tracks().get(0).seconds());

        service.importTracks(found, found.tracks(), "Road", OPTIONS);
        Await.until("it completes", () -> !playlists.isEmpty());
        assertEquals(List.of(root.resolve(TRACK + ".ogg")), playlists.get("Road"));
        assertEquals(List.of("Unknown thing"), service.status().batch().failed(), "a wrong song would be worse than none");
        assertPicture(paths.playlistIcons().resolve(icons.get("Road")), 48, Color.GREEN);
    }

    @Test
    void followsShortSpotifyLinks() throws Exception {
        respond("/short", ("<script>location.replace(\"https:\\/\\/open.spotify.com\\/track\\/" + TRACK + "?si=1\")</script>").getBytes());
        Spotify spotify = new Spotify(new HttpFetcher(), link("/").uri());
        assertEquals("https://open.spotify.com/track/" + TRACK, spotify.resolve(link("/short")).uri().toString());
        assertEquals(Reason.NOT_FOUND, assertThrows(DownloadException.class, () -> spotify.resolve(link("/page.ogg"))).reason());
    }

    @Test
    void explainsWhatSpotifyDoesNotShow() {
        respondLikeSpotify("/playlist/" + LIST, "{\"status\":404,\"title\":\"Page not found\"}");
        respondLikeSpotify("/album/" + LIST, "{\"new\":\"format\"}");
        expectSpotifyFailure("/playlist/" + LIST, Reason.NOT_FOUND);
        expectSpotifyFailure("/album/" + LIST, Reason.TOOL_FAILED);
        expectSpotifyFailure("/episode/" + LIST, Reason.UNSUPPORTED);
    }

    private void expectSpotifyFailure(String path, Reason reason) {
        configuredTools.replaceAll((tool, none) -> ProcessHandle.current().info().command().orElseThrow());
        service.start(MediaLink.parse("https://open.spotify.com" + path).orElseThrow(), OPTIONS);
        Await.until("it fails", () -> service.status().phase() == Phase.FAILED);
        assertEquals(reason, service.status().failure().reason());
    }
}
