package com.void2.simplemusicplayer.library;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.function.LongSupplier;
import java.util.stream.Stream;

/**
 * Playlists and favorites. Kept in memory and written in the background after every change; must be used from the main
 * thread. The files have the format of version 1.0.0.
 */
public final class PlaylistStore {
    private static final Logger LOGGER = LoggerFactory.getLogger(PlaylistStore.class);
    private static final String NAME = "#PLAYLIST:";
    private static final String COLOR = "#COLOR:";
    private static final String ICON = "#ICON:";

    private final MusicPaths paths;
    private final Executor background;
    private final LongSupplier clock;
    private final List<Runnable> listeners = new ArrayList<>();
    private final List<Playlist> playlists;
    private final Set<String> favorites;

    public PlaylistStore(MusicPaths paths, Executor background, LongSupplier clock) {
        this.paths = paths;
        this.background = background;
        this.clock = clock;
        this.playlists = readPlaylists();
        this.favorites = readFavorites();
    }

    public void onChanged(Runnable listener) {
        listeners.add(listener);
    }

    public List<Playlist> all() {
        return List.copyOf(playlists);
    }

    public Optional<Playlist> find(String id) {
        return playlists.stream().filter(playlist -> playlist.id().equals(id)).findFirst();
    }

    /** Tracks of any source that really exist, in playing order. */
    public List<Track> tracks(TrackSource source, TrackLibrary library) {
        return switch (source.kind()) {
            case ALL -> library.tracks();
            case GAME_MUSIC -> library.gameTracks();
            case FAVORITES -> Stream.concat(library.tracks().stream(), library.gameTracks().stream())
                    .filter(track -> favorites.contains(track.key())).toList();
            case PLAYLIST -> find(source.playlistId()).map(Playlist::tracks).orElse(List.of()).stream()
                    .map(library::find).flatMap(Optional::stream).toList();
        };
    }

    // ---- playlists ----

    public Playlist create(String name, List<String> tracks) {
        String readable = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
        String start = readable.substring(0, Math.min(readable.length(), 60)) + "_";
        long number = clock.getAsLong();
        while (find(start + number).isPresent()) number++;
        Playlist created = new Playlist(start + number, oneLine(name), "", "", List.of()).with(tracks);
        playlists.add(created);
        save(created);
        return created;
    }

    /** Replaces the playlist that has the same id. */
    public void update(Playlist changed) {
        for (int i = 0; i < playlists.size(); i++) {
            Playlist old = playlists.get(i);
            if (!old.id().equals(changed.id()) || old.equals(changed)) continue;
            playlists.set(i, changed.withName(oneLine(changed.name())));
            save(playlists.get(i));
        }
    }

    public void delete(String id) {
        if (!playlists.removeIf(playlist -> playlist.id().equals(id))) return;
        background.execute(() -> {
            try {
                Files.deleteIfExists(file(id));
            } catch (IOException e) {
                LOGGER.error("Unable to delete playlist {}", id, e);
            }
        });
        notifyListeners();
    }

    /** Removes a deleted track from everywhere. */
    public void forget(String key) {
        for (Playlist playlist : all()) update(playlist.without(key));
        if (favorites.contains(key)) toggleFavorite(key);
    }

    // ---- favorites ----

    public boolean isFavorite(String key) {
        return favorites.contains(key);
    }

    public void toggleFavorite(String key) {
        if (!favorites.remove(key)) favorites.add(key);
        write(paths.favoritesFile(), String.join("\n", favorites) + "\n");
        notifyListeners();
    }

    // ---- files ----

    private void save(Playlist playlist) {
        List<String> lines = new ArrayList<>();
        lines.add(NAME + playlist.name());
        if (!playlist.color().isEmpty()) lines.add(COLOR + playlist.color());
        if (!playlist.icon().isEmpty()) lines.add(ICON + playlist.icon());
        lines.addAll(playlist.tracks());
        write(file(playlist.id()), String.join("\n", lines) + "\n");
        notifyListeners();
    }

    private void write(Path file, String text) {
        background.execute(() -> {
            try {
                SafeFiles.write(file, text);
            } catch (IOException e) {
                LOGGER.error("Unable to write {}", file, e);
            }
        });
    }

    private void notifyListeners() {
        listeners.forEach(Runnable::run);
    }

    private Path file(String id) {
        return paths.playlists().resolve(id + ".txt");
    }

    private List<Playlist> readPlaylists() {
        List<Playlist> found = new ArrayList<>();
        if (!Files.isDirectory(paths.playlists())) return found;
        try (Stream<Path> files = Files.list(paths.playlists())) {
            files.filter(file -> file.getFileName().toString().endsWith(".txt")).sorted()
                    .map(PlaylistStore::readPlaylist).filter(Objects::nonNull).forEach(found::add);
        } catch (IOException e) {
            LOGGER.error("Unable to read the playlists", e);
        }
        return found;
    }

    private static Playlist readPlaylist(Path file) {
        String id = MusicPaths.baseName(file);
        Playlist playlist = new Playlist(id, id, "", "", List.of());
        List<String> tracks = new ArrayList<>();
        try {
            for (String line : SafeFiles.read(file).lines().map(String::strip).toList()) {
                if (line.startsWith(NAME)) playlist = playlist.withName(line.substring(NAME.length()).strip());
                else if (line.startsWith(COLOR)) playlist = playlist.withLook(color(line.substring(COLOR.length())), playlist.icon());
                else if (line.startsWith(ICON)) playlist = playlist.withLook(playlist.color(), line.substring(ICON.length()).strip());
                else if (!line.isEmpty()) tracks.add(line);
            }
            return playlist.with(tracks);
        } catch (IOException e) {
            LOGGER.error("Unable to read playlist {}", file, e);
            return null;
        }
    }

    private static String color(String text) {
        String digits = text.strip().replace("#", "");
        return digits.matches("[0-9a-fA-F]{6}") ? digits : "";
    }

    private static String oneLine(String name) {
        return name.replaceAll("\\p{Cntrl}+", " ").strip();
    }

    private Set<String> readFavorites() {
        Set<String> found = new LinkedHashSet<>();
        if (!Files.isRegularFile(paths.favoritesFile())) return found;
        try {
            SafeFiles.read(paths.favoritesFile()).lines().map(String::strip).filter(line -> !line.isEmpty()).forEach(found::add);
        } catch (IOException e) {
            LOGGER.error("Unable to read the favorites", e);
        }
        return found;
    }
}
