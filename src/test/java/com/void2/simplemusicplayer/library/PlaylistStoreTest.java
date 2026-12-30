package com.void2.simplemusicplayer.library;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PlaylistStoreTest {
    @TempDir
    Path root;

    private MusicPaths paths;
    private PlaylistStore store;

    @BeforeEach
    void open() {
        paths = new MusicPaths(root);
        store = new PlaylistStore(paths, Runnable::run, () -> 1000);
    }

    @Test
    void readsFilesOfTheFirstVersion() throws IOException {
        Files.createDirectories(paths.playlists());
        Files.writeString(paths.playlists().resolve("rock_1.txt"),
                "#PLAYLIST:Рок\n#COLOR:FF0000\n#ICON:guitar.png\nb.ogg\n#1 hit.ogg\n\na.ogg\n");
        Files.writeString(paths.playlists().resolve("bare.txt"), "#COLOR:red\n");
        Files.writeString(paths.favoritesFile(), "b.ogg\na.ogg\n");
        open();
        assertEquals(new Playlist("rock_1", "Рок", "FF0000", "guitar.png", List.of("b.ogg", "#1 hit.ogg", "a.ogg")),
                store.find("rock_1").orElseThrow());
        assertEquals(new Playlist("bare", "bare", "", "", List.of()), store.find("bare").orElseThrow());
        assertTrue(store.isFavorite("a.ogg"));
    }

    @Test
    void keepsChangesAfterARestart() {
        Playlist mine = store.create("My  mix\n!", List.of("a", "b", "c", "a"));
        Playlist same = store.create("My mix", List.of());
        assertNotEquals(mine.id(), same.id());
        store.update(mine.withMoved("c", "a").withLook("00FF00", "x.png").withName("Mix"));
        store.toggleFavorite("z");
        store.toggleFavorite("b");
        open();
        assertEquals(new Playlist(mine.id(), "Mix", "00FF00", "x.png", List.of("c", "a", "b")), store.find(mine.id()).orElseThrow());

        store.forget("b");
        store.delete(same.id());
        open();
        assertEquals(List.of("c", "a"), store.find(mine.id()).orElseThrow().tracks());
        assertEquals(1, store.all().size());
        assertTrue(store.isFavorite("z"));
        assertFalse(store.isFavorite("b"));
    }

    @Test
    void movesTracks() {
        Playlist playlist = new Playlist("id", "name", "", "", List.of("a", "b", "c"));
        assertEquals(List.of("b", "a", "c"), playlist.withMoved("a", "c").tracks());
        assertEquals(List.of("b", "c", "a"), playlist.withMoved("a", null).tracks());
        assertEquals(playlist, playlist.withMoved("a", "a"));
        assertEquals(playlist, playlist.withMoved("x", "a"));
    }

    @Test
    void namesNeverLeaveTheFolder() {
        for (String name : List.of("../../evil", "Плейлист", "CON", "x".repeat(500))) {
            Playlist playlist = store.create(name, List.of());
            assertTrue(playlist.id().matches("[a-z0-9_]{1,80}"), playlist.id());
            assertTrue(Files.isRegularFile(paths.playlists().resolve(playlist.id() + ".txt")));
        }
    }
}
