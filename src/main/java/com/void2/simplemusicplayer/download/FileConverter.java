package com.void2.simplemusicplayer.download;

import com.void2.simplemusicplayer.Java17;
import com.void2.simplemusicplayer.download.DownloadException.Reason;
import com.void2.simplemusicplayer.download.DownloadStatus.Batch;
import com.void2.simplemusicplayer.download.DownloadStatus.Phase;
import com.void2.simplemusicplayer.library.MusicPaths;
import com.void2.simplemusicplayer.library.SquarePicture;
import com.void2.simplemusicplayer.library.TrackLibrary;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Turns the user's files of other formats into Ogg Vorbis with ffmpeg. The originals stay where they are. */
public final class FileConverter implements AutoCloseable {
    private static final Logger LOGGER = LoggerFactory.getLogger(FileConverter.class);
    private static final Duration TIMEOUT = Duration.ofMinutes(15);

    private final ExecutorService worker = Executors.newSingleThreadExecutor(Java17.daemons("music-converter", Thread.NORM_PRIORITY));
    private final ToolManager tools;
    private final TrackLibrary library;
    /** Files that were tried already; a damaged one must not be tried forever. */
    private final Set<Path> attempted = new HashSet<>();
    private volatile DownloadStatus status = DownloadStatus.IDLE;
    private Future<?> running;

    /** @param library looks for new files after every conversion */
    public FileConverter(ToolManager tools, TrackLibrary library) {
        this.tools = tools;
        this.library = library;
    }

    /** Files out of {@code files} that {@link #start} would convert. */
    public synchronized List<Path> pending(List<Path> files) {
        return files.stream().filter(file -> !attempted.contains(file)).toList();
    }

    /** If true, {@link #start} would have to install ffmpeg; ask the user first. */
    public boolean needsInstallation() {
        return !tools.missing(EnumSet.of(ExternalTool.FFMPEG)).isEmpty();
    }

    public synchronized void start(List<Path> files) {
        List<Path> sources = pending(files);
        if (sources.isEmpty() || status.phase().isRunning()) return;
        attempted.addAll(sources);
        status = DownloadStatus.of(Phase.PREPARING);
        running = worker.submit(() -> convertAll(sources));
    }

    /** Stops the conversion; the files that are left are not tried again before the next launch. */
    public synchronized void cancel() {
        if (!status.phase().isRunning()) return;
        running.cancel(true);
        status = DownloadStatus.IDLE;
    }

    /** Forgets the result of a finished conversion. */
    public synchronized void dismiss() {
        if (!status.phase().isRunning()) status = DownloadStatus.IDLE;
    }

    public DownloadStatus status() {
        return status;
    }

    @Override
    public void close() {
        worker.shutdownNow();
    }

    private void convertAll(List<Path> sources) {
        try {
            Path ffmpeg = tools.findOrInstall(ExternalTool.FFMPEG,
                    fraction -> status = status.at(Phase.INSTALLING_FFMPEG, fraction));
            List<String> failed = new ArrayList<>();
            for (int i = 0; i < sources.size(); i++) {
                Path source = sources.get(i);
                status = DownloadStatus.of(Phase.CONVERTING).withTitle(MusicPaths.baseName(source))
                        .withBatch(new Batch("", i, sources.size(), failed));
                try {
                    convert(ffmpeg, source);
                    saveCover(ffmpeg, source);
                    library.refresh();
                } catch (DownloadException | IOException e) {
                    LOGGER.error("Unable to convert {}: {}", source, e.getMessage());
                    failed.add(MusicPaths.baseName(source));
                }
            }
            status = DownloadStatus.of(Phase.DONE);
        } catch (InterruptedException e) {
            status = DownloadStatus.IDLE;
        } catch (DownloadException e) {
            LOGGER.error("Unable to convert music ({}): {}", e.reason(), e.getMessage());
            status = status.failed(e);
        }
    }

    private static void convert(Path ffmpeg, Path source) throws DownloadException, IOException, InterruptedException {
        Path target = TrackLibrary.convertedFile(source);
        Path unfinished = target.resolveSibling(target.getFileName() + ".part");
        StringBuffer output = new StringBuffer();
        try {
            int exitCode = ProcessRunner.run(command(ffmpeg, source, unfinished), source.getParent(), TIMEOUT,
                    line -> output.append(line).append('\n'));
            if (exitCode != 0 || !Files.isRegularFile(unfinished) || Files.size(unfinished) == 0) {
                throw new DownloadException(Reason.TOOL_FAILED, output.toString().strip());
            }
            Files.move(unfinished, target, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(unfinished);
        }
    }

    /** Ogg Vorbis gets no cover from ffmpeg, so it becomes a file of its own. Most files have none. */
    private void saveCover(Path ffmpeg, Path source) throws InterruptedException {
        MusicPaths paths = library.paths();
        Path cover = paths.coverFile(paths.root().relativize(TrackLibrary.convertedFile(source)).toString());
        if (Files.exists(cover)) return;
        Path picture = cover.resolveSibling(cover.getFileName() + ".part.png");
        try {
            Files.createDirectories(cover.getParent());
            ProcessRunner.run(coverCommand(ffmpeg, source, picture), source.getParent(), TIMEOUT, line -> { });
            if (Files.isRegularFile(picture)) SquarePicture.save(picture, cover, TrackLibrary.COVER_SIZE);
        } catch (DownloadException | IOException e) {
            LOGGER.warn("Unable to save the cover of {}: {}", source, e.toString());
        } finally {
            try {
                Files.deleteIfExists(picture);
            } catch (IOException e) {
                LOGGER.warn("Unable to delete {}: {}", picture, e.toString());
            }
        }
    }

    /** Takes only attached pictures, not the first frame of a video. */
    static List<String> coverCommand(Path ffmpeg, Path source, Path target) {
        return List.of(ffmpeg.toString(), "-nostdin", "-y", "-v", "error", "-i", source.toString(),
                "-map", "0:v", "-map", "-0:V", "-frames:v", "1", "-update", "1", target.toString());
    }

    static List<String> command(Path ffmpeg, Path source, Path target) {
        return List.of(ffmpeg.toString(), "-nostdin", "-y", "-v", "error", "-i", source.toString(),
                "-vn", "-c:a", "libvorbis", "-q:a", "5", "-f", "ogg", target.toString());
    }
}
