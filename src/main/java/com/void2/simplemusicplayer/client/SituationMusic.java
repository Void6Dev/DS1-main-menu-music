package com.void2.simplemusicplayer.client;

import com.void2.simplemusicplayer.config.MusicChoice;
import com.void2.simplemusicplayer.config.Situation;
import com.void2.simplemusicplayer.library.Track;
import com.void2.simplemusicplayer.player.BackgroundMusic.Program;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

/** Chooses the background music for what happens in the game, but does not follow every short change. */
public final class SituationMusic {
    private static final int TICKS_PER_SECOND = 20;
    /** How long to wait for silence, in case the music is wanted again soon. */
    private static final int SILENCE_DELAY_SECONDS = 3;

    private final Predicate<Situation> fits;
    private final Function<Situation, MusicChoice> choices;
    private final Function<MusicChoice, List<Track>> tracks;
    private Situation current;
    private Situation next;
    private int ticksLeft;
    private Program program;

    /**
     * @param fits    whether a situation is there now
     * @param choices what the user has chosen for a situation
     * @param tracks  has to return the same list as long as nothing changes
     */
    public SituationMusic(Predicate<Situation> fits, Function<Situation, MusicChoice> choices, Function<MusicChoice, List<Track>> tracks) {
        this.fits = fits;
        this.choices = choices;
        this.tracks = tracks;
    }

    /** The situation whose music is wanted now. */
    public Optional<Situation> current() {
        return Optional.ofNullable(current);
    }

    /** Has to be called every tick. @return the music to play now, null for none */
    public Program tick() {
        Situation found = find();
        if (found == current) {
            next = found;
        } else if (found != next) {
            next = found;
            ticksLeft = delay(found);
        }
        if (next != current && --ticksLeft < 0) current = next;
        program = programOf(current);
        return program;
    }

    private Situation find() {
        for (Situation situation : Situation.values()) {
            if (!tracks.apply(choices.apply(situation)).isEmpty() && fits.test(situation)) return situation;
        }
        return null;
    }

    private int delay(Situation found) {
        // Entering and leaving a world is never an accident.
        if (current == Situation.MENU || fits.test(Situation.MENU)) return 0;
        return (found == null ? SILENCE_DELAY_SECONDS : found.delaySeconds()) * TICKS_PER_SECOND;
    }

    private Program programOf(Situation situation) {
        if (situation == null) return null;
        MusicChoice choice = choices.apply(situation);
        List<Track> wanted = tracks.apply(choice);
        if (wanted.isEmpty()) return null;
        // Two situations with the same music are one program, so it goes on when one follows the other.
        String id = choice.format();
        boolean same = program != null && program.id().equals(id) && program.tracks() == wanted;
        return same ? program : new Program(id, wanted, situation.fadeSeconds());
    }
}
