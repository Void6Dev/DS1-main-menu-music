package com.void2.simplemusicplayer.client;

import com.void2.simplemusicplayer.library.Track;
import com.void2.simplemusicplayer.player.MusicPlayer;
import com.void2.simplemusicplayer.player.PlayerState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.Executor;

/** Writes the state of the player soon after a change and regularly while music plays, in case the game crashes. */
final class StateSaver {
    private static final Logger LOGGER = LoggerFactory.getLogger(StateSaver.class);
    /** Sliders change the settings many times a second. */
    private static final int DELAY_TICKS = 40;
    private static final int PLAYING_INTERVAL_TICKS = 600;

    private final Path file;
    private final Executor background;
    private PlayerState state;
    private int ticksUntilSave = PLAYING_INTERVAL_TICKS;

    StateSaver(Path file, Executor background, PlayerState initial) {
        this.file = file;
        this.background = background;
        this.state = initial;
    }

    /** The state as of the last save. */
    PlayerState state() {
        return state;
    }

    void requestSave() {
        ticksUntilSave = Math.min(ticksUntilSave, DELAY_TICKS);
    }

    void tick(MusicPlayer player) {
        if (--ticksUntilSave > 0) return;
        PlayerState changed = capture(player);
        if (!changed.equals(state)) {
            state = changed;
            background.execute(() -> write(changed));
        }
        ticksUntilSave = PLAYING_INTERVAL_TICKS;
    }

    void saveNow(MusicPlayer player) {
        state = capture(player);
        PlayerState last = state;
        background.execute(() -> write(last));
    }

    /** Remembers the last track the user has chosen; the background music starts by itself anyway. */
    private PlayerState capture(MusicPlayer player) {
        Optional<Track> current = player.isPlayingBackground() ? Optional.empty() : player.current();
        return current
                .map(track -> new PlayerState(player.settings(), track.file().toString(), player.progress().currentFraction()))
                .orElse(new PlayerState(player.settings(), state.lastTrack(), state.lastPosition()));
    }

    private void write(PlayerState changed) {
        try {
            changed.write(file);
        } catch (IOException e) {
            LOGGER.error("Unable to save the state of the player", e);
        }
    }
}
