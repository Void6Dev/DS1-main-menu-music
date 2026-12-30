package com.void2.simplemusicplayer.download;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.void2.simplemusicplayer.download.DownloadException.Reason;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;

/** Runs yt-dlp: reads playlists, searches YouTube and extracts the audio of a page as Ogg Vorbis together with its cover. */
final class YtDlp {
    static final String AUDIO_FILE = "audio.ogg";
    static final String COVER_FILE = "audio.png";

    /** Playlists made up by YouTube on the fly never end. */
    private static final int MAX_PLAYLIST_SIZE = 500;
    private static final int SEARCH_RESULTS = 8;
    /** YouTube refuses about every fifth download for no reason and allows it a moment later. */
    private static final int MAX_ATTEMPTS = 3;
    private static final String REFUSED = "HTTP Error 403";
    private static final Duration LIST_TIMEOUT = Duration.ofMinutes(5);
    private static final Duration DOWNLOAD_TIMEOUT = Duration.ofMinutes(30);
    private static final String INFO_PREFIX = "smp-info ";
    private static final String PLAYLIST_PREFIX = "smp-playlist ";
    private static final String PROGRESS_PREFIX = "smp-progress ";
    private static final String ERROR_PREFIX = "ERROR: ";
    /** What YouTube calls videos that cannot be watched. */
    private static final Set<String> UNAVAILABLE = Set.of("[Private video]", "[Deleted video]");
    /** The loudness streaming services use; the filter works at a higher sample rate than Vorbis needs. */
    private static final String LOUDNESS_FILTER = "-af loudnorm=I=-14:TP=-1.5:LRA=11 -ar 48000";

    /** What yt-dlp knows about a track. */
    record Entry(String title, String url, Double duration, String channel, List<String> artists) {
        String artist() {
            return artists == null ? "" : String.join(", ", artists);
        }

        private RemoteTrack track() {
            if (title == null || url == null || UNAVAILABLE.contains(title)) return null;
            return MediaLink.parse(url)
                    .map(link -> new RemoteTrack(title, Objects.requireNonNullElse(channel, ""), duration == null ? 0 : duration, link))
                    .orElse(null);
        }
    }

    private record Thumbnail(String url) {}

    private record PlaylistInfo(String title, List<Thumbnail> thumbnails) {}

    private final Path executable;
    private final Path ffmpeg;

    YtDlp(Path executable, Path ffmpeg) {
        this.executable = executable;
        this.ffmpeg = ffmpeg;
    }

    RemotePlaylist readPlaylist(MediaLink link, Path folder) throws DownloadException, InterruptedException {
        OutputParser output = list(playlistCommand(link), folder);
        String name = output.playlist.title() == null ? "" : output.playlist.title();
        // The largest picture comes last.
        String cover = output.playlist.thumbnails() == null || output.playlist.thumbnails().isEmpty()
                ? "" : Objects.requireNonNullElse(output.playlist.thumbnails().getLast().url(), "");
        return new RemotePlaylist(link, name.isBlank() ? "YouTube" : name, cover, output.tracks(), output.entries.size() < MAX_PLAYLIST_SIZE);
    }

    /** Videos that YouTube finds, the most relevant first. */
    List<RemoteTrack> search(String query, Path folder) throws DownloadException, InterruptedException {
        return list(searchCommand(query), folder).tracks();
    }

    private static OutputParser list(List<String> command, Path folder) throws DownloadException, InterruptedException {
        OutputParser parser = new OutputParser(entry -> { }, fraction -> { });
        int exitCode = ProcessRunner.run(command, folder, LIST_TIMEOUT, parser::accept);
        if (parser.entries.isEmpty()) throw failure(parser, exitCode);
        return parser;
    }

    /** Leaves {@link #AUDIO_FILE} and maybe {@link #COVER_FILE} in {@code folder}. */
    void download(MediaLink link, Path folder, long maxBytes, ImportOptions options, Consumer<Entry> onInfo, DoubleConsumer onProgress)
            throws DownloadException, InterruptedException {
        for (int attempt = 1; ; attempt++) {
            OutputParser parser = new OutputParser(onInfo, onProgress);
            int exitCode = ProcessRunner.run(downloadCommand(link, maxBytes, options), folder, DOWNLOAD_TIMEOUT, parser::accept);
            // A failed cover makes the exit code non-zero although the audio is fine.
            if (Files.isRegularFile(folder.resolve(AUDIO_FILE))) return;
            if (attempt == MAX_ATTEMPTS || !parser.error.contains(REFUSED)) throw failure(parser, exitCode);
        }
    }

    private static DownloadException failure(OutputParser parser, int exitCode) {
        return new DownloadException(Reason.TOOL_FAILED,
                parser.error.isEmpty() ? "yt-dlp exited with code " + exitCode : parser.error);
    }

    List<String> playlistCommand(MediaLink link) {
        return command(link.uri().toString(), List.of("--flat-playlist", "--playlist-end", Integer.toString(MAX_PLAYLIST_SIZE),
                "--print", INFO_PREFIX + "%(.{title,url,duration,channel})j",
                "--print", "playlist:" + PLAYLIST_PREFIX + "%(.{title,thumbnails})j"));
    }

    List<String> searchCommand(String query) {
        return command("ytsearch" + SEARCH_RESULTS + ":" + query, List.of("--flat-playlist",
                "--print", INFO_PREFIX + "%(.{title,url,duration,channel})j"));
    }

    List<String> downloadCommand(MediaLink link, long maxBytes, ImportOptions options) {
        List<String> arguments = new ArrayList<>(List.of(
                "--no-playlist", "--match-filters", "!is_live", "--max-filesize", Long.toString(maxBytes),
                "--ffmpeg-location", ffmpeg.toString(),
                "--extract-audio", "--audio-format", "vorbis", "--audio-quality", Integer.toString(options.quality().level),
                "--output", "audio.%(ext)s",
                "--no-simulate", "--progress", "--newline",
                "--print", "before_dl:" + INFO_PREFIX + "%(.{title,artists})j",
                "--progress-template", "download:" + PROGRESS_PREFIX + "%(progress._percent_str)s"));
        if (options.normalize()) {
            // Vorbis would be copied as it is, and a copy cannot be filtered.
            arguments.addAll(List.of("--format", "bestaudio[acodec!=?vorbis]/bestaudio/best",
                    "--postprocessor-args", "ExtractAudio+ffmpeg_o:" + LOUDNESS_FILTER));
        } else {
            arguments.addAll(List.of("--format", "bestaudio/best"));
        }
        if (options.covers() != CoverStyle.NONE) arguments.addAll(List.of("--write-thumbnail", "--convert-thumbnails", "png"));
        return command(link.uri().toString(), arguments);
    }

    private List<String> command(String address, List<String> options) {
        List<String> command = new ArrayList<>(List.of(executable.toString(),
                "--ignore-config", "--no-warnings", "--color", "never", "--encoding", "utf-8",
                "--socket-timeout", "20", "--retries", "5"));
        command.addAll(options);
        // Everything after "--" is an address, even if it looks like an option.
        command.addAll(List.of("--", address));
        return command;
    }

    static final class OutputParser {
        private static final Gson GSON = new Gson();

        private final Consumer<Entry> onInfo;
        private final DoubleConsumer onProgress;
        final List<Entry> entries = new ArrayList<>();
        PlaylistInfo playlist = new PlaylistInfo(null, null);
        volatile String error = "";

        OutputParser(Consumer<Entry> onInfo, DoubleConsumer onProgress) {
            this.onInfo = onInfo;
            this.onProgress = onProgress;
        }

        void accept(String line) {
            if (line.startsWith(INFO_PREFIX)) {
                parse(line.substring(INFO_PREFIX.length()), Entry.class, entry -> {
                    entries.add(entry);
                    onInfo.accept(entry);
                });
            } else if (line.startsWith(PLAYLIST_PREFIX)) {
                parse(line.substring(PLAYLIST_PREFIX.length()), PlaylistInfo.class, info -> playlist = info);
            } else if (line.startsWith(PROGRESS_PREFIX)) {
                onProgress.accept(parsePercent(line.substring(PROGRESS_PREFIX.length())));
            } else if (line.startsWith(ERROR_PREFIX) && error.isEmpty()) {
                error = line.substring(ERROR_PREFIX.length());
            }
        }

        /** The entries that can be downloaded. */
        List<RemoteTrack> tracks() {
            return entries.stream().map(Entry::track).filter(Objects::nonNull).toList();
        }

        private static <T> void parse(String json, Class<T> type, Consumer<T> onParsed) {
            try {
                T parsed = GSON.fromJson(json, type);
                if (parsed != null) onParsed.accept(parsed);
            } catch (JsonParseException ignored) {
                // The track just stays unnamed.
            }
        }

        private static double parsePercent(String text) {
            try {
                return Double.parseDouble(text.strip().replace("%", "")) / 100;
            } catch (NumberFormatException e) {
                return DownloadStatus.UNKNOWN;
            }
        }
    }
}
