package com.void2.simplemusicplayer.config;

import com.void2.simplemusicplayer.library.TrackSource;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MusicChoiceTest {
    @Test
    void isTheSameAfterSaving() {
        for (MusicChoice choice : List.of(MusicChoice.NOTHING, MusicChoice.of("Альбом/song.ogg"), MusicChoice.of(TrackSource.ALL),
                MusicChoice.of(TrackSource.FAVORITES), MusicChoice.of(TrackSource.GAME_MUSIC),
                MusicChoice.of(new TrackSource(TrackSource.Kind.PLAYLIST, "id-1")))) {
            assertEquals(choice, MusicChoice.parse(choice.format()));
        }
        assertTrue(MusicChoice.parse("").isNothing());
        assertFalse(MusicChoice.of(TrackSource.ALL).isNothing());
        assertEquals("song.ogg", MusicChoice.parse("song.ogg").track(), "written by version 1.0.0");
    }
}
