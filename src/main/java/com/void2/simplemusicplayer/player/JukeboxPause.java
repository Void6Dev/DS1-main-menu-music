package com.void2.simplemusicplayer.player;

import com.void2.simplemusicplayer.audio.PlaybackSnapshot.State;

/** Pauses the music while a jukebox plays nearby. If the user goes on listening anyway, it does not insist. */
public final class JukeboxPause {
    private static final float FADE_SECONDS = 1f;

    private final MusicPlayer player;
    private boolean recordHeard;
    /** The pause was made here and not by the user. */
    private boolean pausing;
    /** The player has reported the pause, which takes a moment. Anything else than a pause is the user's will then. */
    private boolean paused;

    public JukeboxPause(MusicPlayer player) {
        this.player = player;
    }

    /** @param heard whether a jukebox plays close enough now */
    public void tick(boolean heard) {
        State state = player.state();
        if (pausing) {
            if (state == State.PAUSED) paused = true;
            else if (paused || state == State.IDLE) pausing = false;
        }
        if (heard && !recordHeard && state == State.PLAYING) {
            player.pauseSoftly(FADE_SECONDS);
            pausing = true;
            paused = false;
        } else if (!heard && pausing) {
            player.resumeSoftly(FADE_SECONDS);
            pausing = false;
        }
        recordHeard = heard;
    }
}
