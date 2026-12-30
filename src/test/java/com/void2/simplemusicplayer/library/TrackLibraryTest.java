package com.void2.simplemusicplayer.library;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

class TrackLibraryTest {
    @TempDir
    Path folder;

    private MusicPaths paths;
    private TrackLibrary library;

    @BeforeEach
    void createLibrary() throws IOException {
        paths = new MusicPaths(folder.resolve("simplemusicplayer"));
        paths.createFolders();
        library = new TrackLibrary(paths, new GameMusic(folder.resolve("assets"), "17"), Runnable::run, Runnable::run);
    }

    private Path file(String name) throws IOException {
        Path file = paths.root().resolve(name);
        Files.createDirectories(file.getParent());
        return Files.createFile(file);
    }

    private Track refreshAndFind(String key) {
        library.refresh().join();
        return library.find(key).orElseThrow();
    }

    private List<String> keys() {
        return library.tracks().stream().map(Track::key).toList();
    }

    @Test
    void findsMusicButNotItsOwnFiles() throws IOException {
        file("Альбом/Песня.v2.MP3");
        file("0123.ogg");
        file("notes.txt");
        file("temp/audio.ogg");
        file("Альбом/previews/live.wav");
        Files.writeString(paths.root().resolve("0123.title"), " Author - Title \n");
        library.refresh().join();

        assertEquals(List.of("0123.ogg", "Альбом/previews/live.wav", "Альбом/Песня.v2.MP3"), keys());
        Track download = library.find("0123.ogg").orElseThrow();
        assertEquals("Author", download.artist());
        assertEquals("Title", download.song());
        assertEquals(paths.covers().resolve("0123.png"), download.cover());
        Track song = library.find(paths.root().resolve("Альбом/Песня.v2.MP3")).orElseThrow();
        assertEquals("Песня.v2", song.song());
        assertEquals("", song.artist());
    }

    @Test
    void showsConvertedMusicOnce() throws IOException {
        file("old.mp3");
        file("old.ogg");
        file("done.flac");
        file("done.ogg");
        Path waiting = file("waiting.m4a");
        library.refresh().join();
        assertEquals(List.of("done.ogg", "old.ogg"), keys());
        assertEquals(List.of(waiting), library.convertible());
    }

    @Test
    void renamingKeepsTheFile() throws IOException {
        Path file = file("song.ogg");
        Track track = refreshAndFind("song.ogg");
        library.rename(track, "../../Another: \"name\"").join();
        Track renamed = library.find("song.ogg").orElseThrow();
        assertEquals("../../Another: \"name\"", renamed.title());
        assertTrue(renamed.is(track));
        assertTrue(Files.exists(file));
    }

    @Test
    void deletesEverythingThatBelongsToATrack() throws IOException {
        file("song.ogg");
        file("song.flac");
        file("song.title");
        file("song 2.ogg");
        file("previews/song.png");
        Track track = refreshAndFind("song.ogg");
        List<Path> files = library.filesOf(track);
        assertEquals(List.of("song.flac", "song.ogg"), files.stream().map(path -> path.getFileName().toString()).toList());
        library.delete(track, files).join();
        assertEquals(List.of("song 2.ogg"), keys());
        assertFalse(Files.exists(track.cover()));
        assertFalse(Files.exists(paths.titleFile(track.file())));
    }

    private Path dropped(String name, String content) throws IOException {
        Path file = folder.resolve("dropped").resolve(name);
        Files.createDirectories(file.getParent());
        return Files.writeString(file, content);
    }

    @Test
    void addsDroppedFiles() throws IOException {
        file("song.wav");
        Path song = dropped("song.wav", "another song");
        Path flac = dropped("lossless.flac", "flac");
        dropped("Album/1.wav", "one");
        dropped("Album/CD 2/1.wav", "two");
        dropped("Album/cover.jpg", "picture");
        List<Path> files = List.of(song, dropped("notes.txt", "text"), flac, folder.resolve("dropped/Album"), folder.resolve("gone.wav"));

        List<String> added = library.add(files).join();
        assertEquals(List.of("song 2.wav", "lossless.ogg", "Album/1.wav", "Album/CD 2/1.wav"), added);
        assertEquals(List.of("Album/1.wav", "Album/CD 2/1.wav", "song 2.wav", "song.wav"), keys().stream().sorted().toList());
        assertEquals(1, library.convertible().size());
        assertEquals("another song", Files.readString(paths.root().resolve("song 2.wav")));
        assertTrue(Files.exists(song), "the original stays");

        assertEquals(added, library.add(files).join(), "the same files are not copied again");
        assertEquals(4, library.tracks().size());
        assertEquals(List.of("song.wav"), library.add(List.of(paths.root().resolve("song.wav"))).join(), "it is there already");
    }

    @Test
    void addsFoldersWithReservedNames() throws IOException {
        dropped("tools/1.wav", "one");
        assertEquals(List.of("tools 2/1.wav"), library.add(List.of(folder.resolve("dropped/tools"))).join());
        assertEquals(List.of("tools 2/1.wav"), keys());
    }

    @Test
    void takesTitlesAndCoversFromTheFiles() throws IOException, URISyntaxException {
        Path tagged = Path.of(Objects.requireNonNull(getClass().getResource("/audio/tagged.mp3")).toURI());
        library.add(List.of(tagged)).join();
        Track track = library.find("tagged.mp3").orElseThrow();
        assertEquals("Кино", track.artist());
        assertEquals("Кукушка", track.song());
        assertTrue(Math.abs(System.currentTimeMillis() - track.added()) < 60_000, "it is new here, however old the file is");
        assertFalse(Files.exists(track.cover()));
        library.extractCover(track.cover());
        assertTrue(Files.exists(track.cover()));
        library.extractCover(paths.coverFile("unknown.mp3"));

        library.rename(track, "Мой заголовок").join();
        assertEquals("Мой заголовок", library.find("tagged.mp3").orElseThrow().title(), "the user knows better");
    }

    @Test
    void notifiesOnlyAboutChanges() throws IOException {
        int[] changes = {0};
        library.onChanged(() -> changes[0]++);
        library.refresh().join();
        assertEquals(0, changes[0]);
        file("song.wav");
        library.refresh().join();
        library.refresh().join();
        assertEquals(1, changes[0]);
    }

    @Test
    void findsTheMusicOfTheGame() throws IOException {
        Path assets = folder.resolve("assets");
        Files.createDirectories(assets.resolve("indexes"));
        Files.createDirectories(assets.resolve("objects/ab"));
        Files.createFile(assets.resolve("objects/ab/abc"));
        Files.writeString(assets.resolve("indexes/17.json"), """
                {"objects": {
                    "minecraft/sounds/music/game/a_familiar_room.ogg": {"hash": "abc", "size": 1},
                    "minecraft/sounds/music/game/missing.ogg": {"hash": "def", "size": 1},
                    "minecraft/sounds/mob/cat/meow1.ogg": {"hash": "abc", "size": 1}
                }}""");
        Track track = refreshAndFind("abc");
        assertEquals("A Familiar Room", track.title());
        assertEquals(List.of(track), library.gameTracks());
        assertTrue(library.tracks().isEmpty());
        assertEquals("Minecraft 2", GameMusic.readableName("music/minecraft2.ogg"));
    }
}
