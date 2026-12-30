package com.void2.simplemusicplayer.client;

import com.void2.simplemusicplayer.config.MusicChoice;
import com.void2.simplemusicplayer.config.Situation;
import com.void2.simplemusicplayer.library.Track;
import com.void2.simplemusicplayer.player.BackgroundMusic.Program;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class SituationMusicTest {
    private final Set<Situation> now = EnumSet.of(Situation.MENU);
    private final Map<Situation, MusicChoice> choices = new EnumMap<>(Situation.class);
    private final Map<MusicChoice, List<Track>> tracks = new HashMap<>();
    private final SituationMusic music = new SituationMusic(now::contains,
            situation -> choices.getOrDefault(situation, MusicChoice.NOTHING), choice -> tracks.getOrDefault(choice, List.of()));

    private void choose(Situation situation, String key) {
        MusicChoice choice = MusicChoice.of(key);
        choices.put(situation, choice);
        tracks.computeIfAbsent(choice, chosen -> List.of(new Track(key, Path.of(key), key, Path.of("cover.png"), 0, 0)));
    }

    private void enter(Situation... situations) {
        now.clear();
        now.addAll(List.of(situations));
    }

    private String tick(double seconds) {
        Program program = music.tick();
        for (int tick = 1; tick < seconds * 20; tick++) program = music.tick();
        return program == null ? "" : program.id();
    }

    @Test
    void theFirstSituationWithMusicCounts() {
        choose(Situation.MENU, "menu");
        choose(Situation.NETHER, "nether");
        choose(Situation.BOSS, "boss");
        assertEquals("menu", tick(0));
        enter(Situation.NETHER, Situation.WORLD);
        assertEquals("nether", tick(0), "nothing to wait for after the menu");
        enter(Situation.BOSS, Situation.NETHER, Situation.WORLD);
        assertEquals("boss", tick(0), "a fight does not wait");
        assertEquals(Optional.of(Situation.BOSS), music.current());
        choices.remove(Situation.BOSS);
        assertEquals("nether", tick(2));
        enter(Situation.MENU);
        assertEquals("menu", tick(0));
    }

    @Test
    void crossingABorderShortlyChangesNothing() {
        choose(Situation.FOREST, "forest");
        choose(Situation.DESERT, "desert");
        enter(Situation.FOREST, Situation.WORLD);
        assertEquals("forest", tick(6));
        for (int i = 0; i < 5; i++) {
            enter(Situation.DESERT, Situation.WORLD);
            assertEquals("forest", tick(3));
            enter(Situation.FOREST, Situation.WORLD);
            assertEquals("forest", tick(1));
        }
        enter(Situation.DESERT, Situation.WORLD);
        assertEquals("desert", tick(6));
        enter(Situation.WORLD);
        assertEquals("desert", tick(2));
        assertEquals("", tick(2), "nothing is chosen for the rest of the world");
    }

    @Test
    void theProgramStaysTheSameUntilTheMusicChanges() {
        choose(Situation.WORLD, "calm");
        choose(Situation.NIGHT, "calm");
        enter(Situation.WORLD);
        tick(6);
        Program day = music.tick();
        enter(Situation.NIGHT, Situation.WORLD);
        tick(6);
        assertEquals(Optional.of(Situation.NIGHT), music.current());
        assertSame(day, music.tick(), "the same music goes on at night");
        tracks.put(MusicChoice.of("calm"), List.of(day.tracks().getFirst(), day.tracks().getFirst()));
        assertEquals(2, music.tick().tracks().size());
        tracks.clear();
        assertEquals("", tick(4), "the playlist was emptied");
    }
}
