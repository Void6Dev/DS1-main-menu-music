package com.void2.simplemusicplayer.library;

import com.void2.simplemusicplayer.audio.AudioFileType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileVisitOption;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Tracks found on disk. Files are touched only in the background, results are delivered on the main thread, and all
 * other methods must be called there.
 */
public final class TrackLibrary {
    private static final Logger LOGGER = LoggerFactory.getLogger(TrackLibrary.class);
    private static final int MAX_DEPTH = 8;
    /** Side of the covers taken out of the user's files. The player does not show larger ones. */
    public static final int COVER_SIZE = 96;
    /** Somebody may drop a whole disk by accident. */
    private static final int MAX_ADDED_FILES = 2000;
    /** Formats that cannot be played directly but can be converted with ffmpeg. */
    private static final Set<String> CONVERTIBLE = Set.of("flac", "m4a", "aac", "opus", "wma", "mp4", "webm");

    private record Contents(List<Track> own, List<Track> game, List<Path> convertible) {
        Stream<Track> all() {
            return Stream.concat(own.stream(), game.stream());
        }
    }

    private record FileVersion(Path file, long modified, long size) {}

    private final MusicPaths paths;
    private final GameMusic gameMusic;
    private final Executor background;
    private final Executor mainThread;
    private final List<Runnable> listeners = new ArrayList<>();
    /** Titles from the tags of files, so that a file is opened again only after a change. Used only in the background. */
    private Map<FileVersion, String> tagTitles = new HashMap<>();
    private volatile Contents contents = new Contents(List.of(), List.of(), List.of());
    private Map<String, Track> byKey = Map.of();

    /** @param background has to run tasks one after another */
    public TrackLibrary(MusicPaths paths, GameMusic gameMusic, Executor background, Executor mainThread) {
        this.paths = paths;
        this.gameMusic = gameMusic;
        this.background = background;
        this.mainThread = mainThread;
    }

    public MusicPaths paths() {
        return paths;
    }

    /** The user's own music. */
    public List<Track> tracks() {
        return contents.own;
    }

    /** The soundtrack of Minecraft. */
    public List<Track> gameTracks() {
        return contents.game;
    }

    /** Files that would become playable after a conversion. */
    public List<Path> convertible() {
        return contents.convertible;
    }

    public void onChanged(Runnable listener) {
        listeners.add(listener);
    }

    public Optional<Track> find(String key) {
        return Optional.ofNullable(byKey.get(key));
    }

    public Optional<Track> find(Path file) {
        return contents.all().filter(track -> track.file().equals(file)).findFirst();
    }

    /**
     * Looks for new and deleted files; may be called from any thread.
     *
     * @return completes once {@link #tracks()} is up to date
     */
    public CompletableFuture<Void> refresh() {
        return change(() -> { });
    }

    /** Gives a track another title. The file keeps its name, so no playlist loses the track. */
    public CompletableFuture<Void> rename(Track track, String title) {
        return change(() -> SafeFiles.write(paths.titleFile(track.file()), title));
    }

    /** All files that belong to the same song: the track itself and what it was converted from. */
    public List<Path> filesOf(Track track) {
        String name = MusicPaths.baseName(track.file());
        try (Stream<Path> files = Files.list(track.file().getParent())) {
            return files.filter(file -> MusicPaths.baseName(file).equals(name))
                    .filter(file -> AudioFileType.of(file.getFileName().toString()).isPresent() || isConvertible(file))
                    .sorted().toList();
        } catch (IOException e) {
            return List.of(track.file());
        }
    }

    /** Deletes {@code files} of a track from the disk together with its title and cover. */
    public CompletableFuture<Void> delete(Track track, List<Path> files) {
        return change(() -> {
            for (Path file : files) Files.deleteIfExists(file);
            Files.deleteIfExists(paths.titleFile(track.file()));
            Files.deleteIfExists(track.cover());
        });
    }

    /**
     * Copies files into the music folder; folders are copied with the music in them. Other files are left out.
     *
     * @return keys of the tracks. Files of a {@link #convertible()} format become tracks only after the conversion
     */
    public CompletableFuture<List<String>> add(List<Path> dropped) {
        List<String> keys = new ArrayList<>();
        return change(() -> {
            for (Path source : dropped) {
                try (Stream<Path> files = Files.walk(source, MAX_DEPTH)) {
                    for (Path file : files.filter(TrackLibrary::isMusic).sorted().limit(MAX_ADDED_FILES).toList()) {
                        // The name of a dropped folder is kept, the way to it is not.
                        keys.add(keyOf(copy(file, source.getParent() == null ? file : source.getParent().relativize(file))));
                    }
                } catch (IOException | UncheckedIOException e) {
                    LOGGER.warn("Unable to add {}: {}", source, e.toString());
                }
            }
        }).thenApply(done -> List.copyOf(keys));
    }

    /** Returns the file inside the music folder: a new copy, or the one that is there already. */
    private Path copy(Path source, Path name) throws IOException {
        if (source.toAbsolutePath().normalize().startsWith(paths.root())) return source.toAbsolutePath().normalize();
        // A folder called like one of the mod's own would never be searched for music.
        if (name.getNameCount() > 1 && !paths.mayContainMusic(paths.root().resolve(name.getName(0).toString()))) {
            name = Path.of(name.getName(0) + " 2").resolve(name.subpath(1, name.getNameCount()).toString());
        }
        Path target = paths.root().resolve(name.toString());
        for (int number = 2; Files.exists(target); number++) {
            if (Files.mismatch(source, target) < 0) return target;
            target = target.resolveSibling(MusicPaths.baseName(name) + " " + number + "." + MusicPaths.extension(name));
        }
        // A half-copied file must not appear in the library.
        Path unfinished = target.resolveSibling(target.getFileName() + ".part");
        Files.createDirectories(target.getParent());
        try {
            Files.copy(source, unfinished, StandardCopyOption.REPLACE_EXISTING);
            Files.move(unfinished, target);
        } finally {
            Files.deleteIfExists(unfinished);
        }
        return target;
    }

    private static boolean isMusic(Path file) {
        return Files.isRegularFile(file) && (AudioFileType.of(file.getFileName().toString()).isPresent() || isConvertible(file));
    }

    /**
     * Takes the cover out of an audio file if it has one. May be called from any thread.
     *
     * @param cover see {@link Track#cover()}
     */
    public void extractCover(Path cover) throws IOException {
        Optional<Track> track = contents.own.stream().filter(candidate -> candidate.cover().equals(cover)).findFirst();
        if (track.isEmpty()) return;
        byte[] picture = AudioTags.readAll(track.get().file()).picture();
        if (picture.length > 0) SquarePicture.save(picture, cover, COVER_SIZE);
    }

    @FunctionalInterface
    private interface FileAction {
        void run() throws IOException;
    }

    private CompletableFuture<Void> change(FileAction action) {
        List<Track> knownGameTracks = contents.game;
        return CompletableFuture.supplyAsync(() -> {
            try {
                action.run();
            } catch (IOException e) {
                LOGGER.error("Unable to change the music folder", e);
            }
            return scan(knownGameTracks);
        }, background).thenAcceptAsync(found -> {
            if (found.equals(contents)) return;
            contents = found;
            byKey = found.all().collect(Collectors.toMap(Track::key, Function.identity(), (first, second) -> first));
            listeners.forEach(Runnable::run);
        }, mainThread).exceptionally(e -> {
            LOGGER.error("Unable to read the music folder", e);
            return null;
        });
    }

    private Contents scan(List<Track> knownGameTracks) {
        List<Path> files = new ArrayList<>();
        try {
            paths.createFolders();
            Files.walkFileTree(paths.root(), EnumSet.of(FileVisitOption.FOLLOW_LINKS), MAX_DEPTH, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(Path folder, BasicFileAttributes attributes) {
                    return paths.mayContainMusic(folder) ? FileVisitResult.CONTINUE : FileVisitResult.SKIP_SUBTREE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
                    if (attributes.isRegularFile()) files.add(file);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException e) {
                    LOGGER.warn("Unable to read {}: {}", file, e.toString());
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            LOGGER.warn("Unable to read the music folder", e);
        }

        Map<FileVersion, String> knownTitles = tagTitles;
        tagTitles = new HashMap<>();
        List<Track> own = new ArrayList<>();
        List<Path> convertible = new ArrayList<>();
        for (Path file : files) {
            Optional<AudioFileType> type = AudioFileType.of(file.getFileName().toString());
            // Version 1.0.0 converted MP3 files to OGG, so there may be two copies of a song.
            boolean converted = type.orElse(null) != AudioFileType.OGG && Files.exists(convertedFile(file));
            if (type.isPresent() && !(converted && type.get() == AudioFileType.MP3)) own.add(describe(file, knownTitles));
            else if (type.isEmpty() && isConvertible(file) && !converted) convertible.add(file);
        }
        own.sort(Comparator.comparing(Track::title, String.CASE_INSENSITIVE_ORDER).thenComparing(Track::key));
        convertible.sort(null);
        // The assets of the game never change while it runs.
        List<Track> game = knownGameTracks.isEmpty() ? gameMusic.find(paths) : knownGameTracks;
        return new Contents(List.copyOf(own), game, List.copyOf(convertible));
    }

    public static Path convertedFile(Path source) {
        return source.resolveSibling(MusicPaths.baseName(source) + ".ogg");
    }

    private static boolean isConvertible(Path file) {
        return CONVERTIBLE.contains(MusicPaths.extension(file).toLowerCase(Locale.ROOT));
    }

    private String keyOf(Path file) {
        Path playable = isConvertible(file) ? convertedFile(file) : file;
        return paths.root().relativize(playable).toString().replace('\\', '/');
    }

    private Track describe(Path file, Map<FileVersion, String> knownTitles) {
        String key = keyOf(file);
        long modified = 0;
        long added = 0;
        long size = 0;
        try {
            BasicFileAttributes attributes = Files.readAttributes(file, BasicFileAttributes.class);
            modified = attributes.lastModifiedTime().toMillis();
            // A copy keeps the time of the last change, so only this one tells when the file came here.
            added = attributes.creationTime().toMillis();
            size = attributes.size();
        } catch (IOException e) {
            LOGGER.warn("Unable to read {}: {}", file, e.toString());
        }
        FileVersion version = new FileVersion(file, modified, size);
        return new Track(key, file, readTitle(version, knownTitles), paths.coverFile(key), modified, added);
    }

    /** The title given by the user or the site, else the one in the file, else the name of the file. */
    private String readTitle(FileVersion version, Map<FileVersion, String> knownTitles) {
        Path file = version.file;
        Path titleFile = paths.titleFile(file);
        try {
            if (Files.isRegularFile(titleFile)) {
                String title = SafeFiles.read(titleFile).strip();
                if (!title.isEmpty()) return title.lines().findFirst().orElseThrow();
            }
        } catch (IOException e) {
            LOGGER.warn("Unable to read {}: {}", titleFile, e.toString());
        }
        String title = knownTitles.computeIfAbsent(version, TrackLibrary::readTagTitle);
        tagTitles.put(version, title);
        return title.isEmpty() ? MusicPaths.baseName(file) : title;
    }

    private static String readTagTitle(FileVersion version) {
        try {
            return AudioTags.readTexts(version.file).fullTitle();
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Unable to read the tags of {}: {}", version.file, e.toString());
            return "";
        }
    }
}
