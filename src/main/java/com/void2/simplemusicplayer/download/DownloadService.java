package com.void2.simplemusicplayer.download;

import com.void2.simplemusicplayer.Java17;
import com.void2.simplemusicplayer.audio.AudioDecoder;
import com.void2.simplemusicplayer.audio.AudioFileType;
import com.void2.simplemusicplayer.download.DownloadException.Reason;
import com.void2.simplemusicplayer.download.DownloadStatus.Batch;
import com.void2.simplemusicplayer.download.DownloadStatus.Phase;
import com.void2.simplemusicplayer.library.MusicPaths;
import com.void2.simplemusicplayer.library.SafeFiles;
import com.void2.simplemusicplayer.library.SquarePicture;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.DoubleConsumer;
import java.util.stream.Stream;

/**
 * Downloads one link at a time into the library; starting another download cancels the running one. A playlist takes two
 * steps: {@link #start} finds out what is in it, {@link #importTracks} downloads the tracks the user has chosen.
 */
public final class DownloadService implements AutoCloseable {
    /** Called on the download thread. */
    public interface Listener {
        void onTrack(Path file);

        /** Nothing more happens until {@link #importTracks} is called. */
        void onPlaylistFound(RemotePlaylist playlist);

        /**
         * @param files at least one track, in the order of the playlist
         * @param icon  file in the icon folder, empty if there is none
         */
        void onPlaylist(String name, List<Path> files, String icon);
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(DownloadService.class);
    private static final long MAX_AUDIO_BYTES = 300L << 20;
    private static final long MAX_PICTURE_BYTES = 10L << 20;
    private static final int PLAYLIST_ICON_SIZE = 48;

    private final ExecutorService worker = Executors.newSingleThreadExecutor(Java17.daemons("music-download", Thread.NORM_PRIORITY));
    private final MusicPaths paths;
    private final ToolManager tools;
    private final HttpFetcher http = new HttpFetcher();
    private final Spotify spotify;
    private final Listener listener;
    private Job job;

    public DownloadService(MusicPaths paths, ToolManager tools, Listener listener) {
        this(paths, tools, listener, Spotify.SITE);
    }

    DownloadService(MusicPaths paths, ToolManager tools, Listener listener, URI spotifySite) {
        this.paths = paths;
        this.tools = tools;
        this.listener = listener;
        this.spotify = new Spotify(http, spotifySite);
    }

    /** Programs that {@link #start} would have to install first; ask the user before going on if there are any. */
    public Set<ExternalTool> missingTools(MediaLink link) {
        return link.directType().isPresent() ? EnumSet.noneOf(ExternalTool.class) : tools.missing(EnumSet.allOf(ExternalTool.class));
    }

    /** Downloads a track, or reads a playlist and leaves it in {@link #foundPlaylist()}. */
    public void start(MediaLink link, ImportOptions options) {
        launch(new Job(options) {
            @Override
            void work() throws DownloadException, IOException, InterruptedException {
                follow(link);
            }
        });
    }

    /**
     * @param tracks what to download of {@code playlist}
     * @param name   what the user wants the playlist to be called
     */
    public void importTracks(RemotePlaylist playlist, List<RemoteTrack> tracks, String name, ImportOptions options) {
        launch(new Job(options) {
            @Override
            void work() throws DownloadException, IOException, InterruptedException {
                importPlaylist(playlist, List.copyOf(tracks), name);
            }
        });
    }

    private synchronized void launch(Job next) {
        cancel();
        job = next;
        job.future = worker.submit(job);
    }

    /** Stops the download; what an import has already saved stays in the library. */
    public synchronized void cancel() {
        if (job == null || !job.status.phase().isRunning()) return;
        job.cancelled = true;
        job.future.cancel(true);
        job.status = job.status.at(Phase.CANCELLED);
    }

    public synchronized DownloadStatus status() {
        return job == null ? DownloadStatus.IDLE : job.status;
    }

    /** The playlist whose tracks have to be chosen now. */
    public synchronized Optional<RemotePlaylist> foundPlaylist() {
        return job == null || job.status.phase() != Phase.CHOOSING ? Optional.empty() : Optional.of(job.found);
    }

    /** True if the track is in the library already, so importing it takes no time. */
    public boolean isSaved(RemoteTrack track) {
        return existingFile(track.link()).isPresent();
    }

    /** Forgets the result of a finished download or a playlist that was found. */
    public synchronized void dismiss() {
        if (job != null && !job.status.phase().isRunning()) job = null;
    }

    @Override
    public void close() {
        cancel();
        worker.shutdownNow();
    }

    private abstract class Job implements Runnable {
        private final ImportOptions options;
        private Future<?> future;
        private RemotePlaylist found;
        private volatile boolean cancelled;
        private volatile DownloadStatus status = DownloadStatus.of(Phase.PREPARING);

        Job(ImportOptions options) {
            this.options = options;
        }

        abstract void work() throws DownloadException, IOException, InterruptedException;

        /** A cancelled job must not bring its status back to life. */
        private void report(DownloadStatus next) {
            synchronized (DownloadService.this) {
                if (!cancelled) status = next;
            }
        }

        private DoubleConsumer reportProgress(Phase phase) {
            return fraction -> report(status.at(phase, fraction));
        }

        @Override
        public void run() {
            try {
                work();
            } catch (InterruptedException e) {
                // Cancelled by the user, nothing to report.
            } catch (DownloadException e) {
                if (cancelled) return;
                LOGGER.error("Download failed ({}): {}", e.reason(), e.getMessage());
                report(status.failed(e));
            } catch (IOException | RuntimeException e) {
                if (cancelled) return;
                LOGGER.error("Download failed", e);
                report(status.failed(new DownloadException(Reason.DISK, e.toString(), e)));
            }
        }

        // ---- what a link leads to ----

        void follow(MediaLink address) throws DownloadException, IOException, InterruptedException {
            MediaLink link = address.isShortSpotify() ? spotify.resolve(address) : address;
            if (link.isPlaylist()) {
                findPlaylist(link);
                return;
            }
            Optional<Path> existing = existingFile(link);
            Path file = existing.isPresent() ? existing.get()
                    : link.directType().isPresent() ? downloadFile(link, link.directType().get())
                    : link.isSpotify() ? downloadSong(prepareYtDlp(), spotify.readSong(link))
                    : downloadPage(prepareYtDlp(), link);
            if (cancelled) return;
            report(status.at(Phase.DONE));
            listener.onTrack(file);
        }

        private void findPlaylist(MediaLink link) throws DownloadException, IOException, InterruptedException {
            YtDlp ytDlp = link.isSpotify() ? null : prepareYtDlp();
            report(status.at(Phase.READING_PLAYLIST));
            Files.createDirectories(paths.temp());
            RemotePlaylist playlist = ytDlp == null ? spotify.readPlaylist(link) : ytDlp.readPlaylist(link, paths.temp());
            if (playlist.tracks().isEmpty()) throw new DownloadException(Reason.TOOL_FAILED, "The playlist is empty");
            if (cancelled) return;
            found = playlist;
            report(status.withBatch(new Batch(playlist.name(), 0, playlist.tracks().size(), List.of())).at(Phase.CHOOSING));
            listener.onPlaylistFound(playlist);
        }

        void importPlaylist(RemotePlaylist playlist, List<RemoteTrack> tracks, String name)
                throws DownloadException, IOException, InterruptedException {
            YtDlp ytDlp = prepareYtDlp();
            List<Path> saved = new ArrayList<>();
            List<String> failed = new ArrayList<>();
            DownloadException lastFailure = null;
            for (int i = 0; i < tracks.size() && !cancelled; i++) {
                RemoteTrack track = tracks.get(i);
                report(DownloadStatus.of(Phase.PREPARING).withTitle(track.title()).withBatch(new Batch(name, i, tracks.size(), failed)));
                try {
                    Optional<Path> existing = existingFile(track.link());
                    saved.add(existing.isPresent() ? existing.get()
                            : track.link().isSpotify() ? downloadSong(ytDlp, withCover(track))
                            : downloadPage(ytDlp, track.link()));
                } catch (DownloadException e) {
                    // Videos that are blocked in some countries are common in playlists.
                    LOGGER.warn("Skipping {} ({}): {}", track.link().uri(), e.reason(), e.getMessage());
                    failed.add(track.title());
                    lastFailure = e;
                }
            }
            if (cancelled) return;
            if (saved.isEmpty()) {
                throw lastFailure != null ? lastFailure : new DownloadException(Reason.TOOL_FAILED, "The playlist is empty");
            }
            String icon = options.playlistIcon() ? saveIcon(playlist) : "";
            report(status.withTitle("").withBatch(new Batch(name, tracks.size(), tracks.size(), failed)).at(Phase.DONE));
            listener.onPlaylist(name, saved, icon);
        }

        private YtDlp prepareYtDlp() throws DownloadException, InterruptedException {
            Path ytDlp = tools.findOrInstall(ExternalTool.YT_DLP, reportProgress(Phase.INSTALLING_YT_DLP));
            Path ffmpeg = tools.findOrInstall(ExternalTool.FFMPEG, reportProgress(Phase.INSTALLING_FFMPEG));
            report(status.at(Phase.PREPARING));
            return new YtDlp(ytDlp, ffmpeg);
        }

        // ---- tracks ----

        private Path downloadFile(MediaLink link, AudioFileType type) throws DownloadException, IOException, InterruptedException {
            return inTemporaryFolder(folder -> {
                report(status.withTitle(link.title()));
                Path audio = folder.resolve("audio." + type.extension());
                http.downloadFile(link.uri(), audio, MAX_AUDIO_BYTES, reportProgress(Phase.DOWNLOADING));
                return addToLibrary(audio, type, link, link.title(), null);
            });
        }

        private Path downloadPage(YtDlp ytDlp, MediaLink page) throws DownloadException, IOException, InterruptedException {
            return inTemporaryFolder(folder -> {
                ytDlp.download(page, folder, MAX_AUDIO_BYTES, options, info -> {
                    if (info.title() == null) return;
                    // The titles of most music videos name the artist themselves.
                    report(status.withTitle(info.title().contains(" - ") ? info.title() : withArtist(info.title(), info.artist())));
                }, this::reportDownload);
                return addToLibrary(folder.resolve(YtDlp.AUDIO_FILE), AudioFileType.OGG, page, status.title(), folder.resolve(YtDlp.COVER_FILE));
            });
        }

        /** Spotify only says which song it is, the recording comes from YouTube. */
        private Path downloadSong(YtDlp ytDlp, Spotify.Song song) throws DownloadException, IOException, InterruptedException {
            RemoteTrack wanted = song.track();
            return inTemporaryFolder(folder -> {
                report(status.withTitle(withArtist(wanted.title(), wanted.author())).at(Phase.SEARCHING));
                RemoteTrack recording = TrackMatcher.best(wanted, ytDlp.search(TrackMatcher.query(wanted), folder))
                        .orElseThrow(() -> new DownloadException(Reason.NO_MATCH, status.title()));
                LOGGER.info("Taking {} for {}", recording.link().uri(), wanted.link().uri());
                Optional<Path> existing = existingFile(recording.link());
                if (existing.isPresent()) return existing.get();

                ytDlp.download(recording.link(), folder, MAX_AUDIO_BYTES, options, info -> { }, this::reportDownload);
                Path cover = folder.resolve(YtDlp.COVER_FILE);
                Path albumCover = folder.resolve("album");
                if (!song.cover().isEmpty() && options.covers() != CoverStyle.NONE && fetchPicture(song.cover(), albumCover)) cover = albumCover;
                return addToLibrary(folder.resolve(YtDlp.AUDIO_FILE), AudioFileType.OGG, wanted.link(), status.title(), cover);
            });
        }

        /** The list of a playlist has no covers; each track has them on its own page. */
        private Spotify.Song withCover(RemoteTrack track) throws InterruptedException {
            if (options.covers() == CoverStyle.NONE) return new Spotify.Song(track, "");
            try {
                return new Spotify.Song(track, spotify.readSong(track.link()).cover());
            } catch (DownloadException e) {
                LOGGER.warn("No cover for {}: {}", track.link().uri(), e.getMessage());
                return new Spotify.Song(track, "");
            }
        }

        private void reportDownload(double fraction) {
            report(fraction >= 1 ? status.at(Phase.CONVERTING) : status.at(Phase.DOWNLOADING, fraction));
        }

        private String withArtist(String title, String artist) {
            return options.artistInTitle() && !artist.isEmpty() ? artist + " - " + title : title;
        }

        /**
         * The audio is moved last, so the library never sees a track without its title and cover.
         *
         * @param cover picture that may not exist, or null
         */
        private Path addToLibrary(Path audio, AudioFileType type, MediaLink from, String title, Path cover)
                throws DownloadException, IOException, InterruptedException {
            try (AudioDecoder decoder = type.open(audio)) {
                LOGGER.debug("Downloaded {} s of audio", decoder.durationSeconds());
            } catch (IOException | RuntimeException e) {
                throw new DownloadException(Reason.NOT_AUDIO, e.getMessage(), e);
            }
            if (cancelled) throw new InterruptedException();
            Path target = targetFile(from, type);
            if (!title.isBlank()) SafeFiles.write(paths.titleFile(target), title.strip());
            if (cover != null && options.covers() != CoverStyle.NONE && Files.isRegularFile(cover)) {
                savePicture(cover, paths.coverFile(target.getFileName().toString()), options.covers().size());
            }
            return Files.move(audio, target, StandardCopyOption.REPLACE_EXISTING);
        }

        // ---- pictures: nice to have, so they never make a download fail ----

        /** @return name of the file in the icon folder, empty if there is no icon */
        private String saveIcon(RemotePlaylist playlist) throws IOException, DownloadException, InterruptedException {
            if (playlist.cover().isEmpty()) return "";
            Path icon = paths.playlistIcons().resolve(playlist.link().fileName() + ".png");
            inTemporaryFolder(folder -> {
                Path picture = folder.resolve("picture");
                if (fetchPicture(playlist.cover(), picture)) savePicture(picture, icon, PLAYLIST_ICON_SIZE);
                return icon;
            });
            return Files.isRegularFile(icon) ? icon.getFileName().toString() : "";
        }

        private boolean fetchPicture(String address, Path target) throws InterruptedException {
            Optional<MediaLink> link = MediaLink.parse(address);
            if (link.isEmpty()) return false;
            try {
                http.downloadFile(link.get().uri(), target, MAX_PICTURE_BYTES, fraction -> { });
                return true;
            } catch (DownloadException e) {
                LOGGER.warn("Unable to download the picture {}: {}", address, e.getMessage());
                return false;
            }
        }

        private void savePicture(Path picture, Path target, int size) {
            try {
                SquarePicture.save(picture, target, size);
            } catch (IOException | RuntimeException e) {
                LOGGER.warn("Unable to use a picture as {}: {}", target, e.toString());
            }
        }
    }

    private Optional<Path> existingFile(MediaLink link) {
        return Stream.of(AudioFileType.values()).map(type -> targetFile(link, type)).filter(Files::isRegularFile).findFirst();
    }

    private Path targetFile(MediaLink link, AudioFileType type) {
        return paths.root().resolve(link.fileName() + "." + type.extension());
    }

    @FunctionalInterface
    private interface FolderAction {
        Path run(Path folder) throws DownloadException, IOException, InterruptedException;
    }

    private Path inTemporaryFolder(FolderAction action) throws DownloadException, IOException, InterruptedException {
        deleteFolder(paths.temp());
        Files.createDirectories(paths.temp());
        try {
            return action.run(paths.temp());
        } finally {
            try {
                deleteFolder(paths.temp());
            } catch (IOException e) {
                // Not worth failing a finished download; the next one tries again.
                LOGGER.warn("Unable to clean up {}", paths.temp(), e);
            }
        }
    }

    private static void deleteFolder(Path folder) throws IOException {
        if (!Files.exists(folder)) return;
        try (Stream<Path> files = Files.walk(folder)) {
            for (Path file : files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(file);
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
    }
}
