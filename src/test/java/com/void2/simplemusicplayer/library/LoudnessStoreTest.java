package com.void2.simplemusicplayer.library;

import com.void2.simplemusicplayer.audio.Loudness;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

class LoudnessStoreTest {
    @TempDir
    Path folder;

    private static Track track(Path file, long modified) {
        return new Track("a folder/song.wav", file, "Song", Path.of("cover.png"), modified, 0);
    }

    @Test
    void measuresEveryTrackOnce() throws IOException, URISyntaxException {
        Path tone = Path.of(Objects.requireNonNull(getClass().getResource("/audio/tone.wav")).toURI());
        Path list = folder.resolve("loudness.txt");
        Loudness measured = new LoudnessStore(list).get(track(tone, 5));

        Path gone = folder.resolve("gone.wav");
        assertEquals(measured, new LoudnessStore(list).get(track(gone, 5)), "remembered after a restart");
        assertThrows(IOException.class, () -> new LoudnessStore(list).get(track(gone, 6)), "a changed file is measured again");

        Files.writeString(list, "nonsense\n1 2 three four\n" + Files.readString(list));
        assertEquals(measured, new LoudnessStore(list).get(track(gone, 5)));
    }
}
