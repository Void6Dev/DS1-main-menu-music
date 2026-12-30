package com.void2.simplemusicplayer.library;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

/**
 * Where the mod keeps its files. The names are the same since version 1.0.0; changing them would lose the user's data.
 *
 * @param root folder with the music itself; everything else is in its subfolders
 */
public record MusicPaths(Path root) {
    private static final Set<String> SERVICE_FOLDERS = Set.of("tools", "previews", "playlist_icons", "playlists", "temp");

    public Path tools() {
        return root.resolve("tools");
    }

    /** Covers, named like the audio files. */
    public Path covers() {
        return root.resolve("previews");
    }

    public Path playlistIcons() {
        return root.resolve("playlist_icons");
    }

    public Path playlists() {
        return root.resolve("playlists");
    }

    public Path temp() {
        return root.resolve("temp");
    }

    public Path favoritesFile() {
        return root.resolve("starred.txt");
    }

    public Path stateFile() {
        return root.resolve("state.properties");
    }

    public Path loudnessFile() {
        return root.resolve("loudness.txt");
    }

    /** Text file with the title of a track, used instead of the file name. */
    public Path titleFile(Path audio) {
        return audio.resolveSibling(baseName(audio) + ".title");
    }

    /** @param key see {@link Track#key()} */
    public Path coverFile(String key) {
        Path audio = root.relativize(root.resolve(key));
        return covers().resolve(audio).resolveSibling(baseName(audio) + ".png");
    }

    /** True for a folder with music, false for the ones listed above. */
    boolean mayContainMusic(Path folder) {
        return !root.equals(folder.getParent()) || !SERVICE_FOLDERS.contains(folder.getFileName().toString());
    }

    public void createFolders() throws IOException {
        Files.createDirectories(covers());
        Files.createDirectories(playlistIcons());
        Files.createDirectories(playlists());
    }

    public static String baseName(Path file) {
        String name = file.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    public static String extension(Path file) {
        String name = file.getFileName().toString();
        return name.substring(name.lastIndexOf('.') + 1);
    }
}
