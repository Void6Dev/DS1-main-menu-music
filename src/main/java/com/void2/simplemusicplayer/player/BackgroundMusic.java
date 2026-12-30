package com.void2.simplemusicplayer.player;

import com.void2.simplemusicplayer.audio.PlaybackSnapshot.State;
import com.void2.simplemusicplayer.library.Track;

import java.util.List;

/**
 * Music of the main menu and of places in the world. It fades from one list of tracks into another and to silence where
 * no music is wanted, never interrupts what the user plays, comes back once that has ended, and stays silent after the
 * user pressed "stop" until other music is wanted.
 */
public final class BackgroundMusic {
    /**
     * What should play now.
     *
     * @param id          tells one program from another; the tracks of the same program may change
     * @param tracks      played in random order; must not be empty
     * @param fadeSeconds how long the music before it fades into this one
     */
    public record Program(String id, List<Track> tracks, float fadeSeconds) {
        public Program {
            if (tracks.isEmpty()) throw new IllegalArgumentException("Nothing to play for " + id);
        }

        private boolean contains(Track track) {
            return tracks.stream().anyMatch(track::is);
        }
    }

    private final MusicPlayer player;
    private final float fadeOutSeconds;
    private Program wanted;
    /** The wanted program has been started already or must not be started. */
    private boolean handled;
    private boolean fadingOut;

    /** @param fadeOutSeconds how long the music fades to silence */
    public BackgroundMusic(MusicPlayer player, float fadeOutSeconds) {
        this.player = player;
        this.fadeOutSeconds = fadeOutSeconds;
        player.onStopped(() -> handled = true);
    }

    /** @param next what should play now, null for nothing */
    public void tick(Program next) {
        boolean changed = next == null ? wanted != null : !next.equals(wanted);
        if (changed && (next == null || wanted == null || !next.id.equals(wanted.id))) handled = false;
        wanted = next;

        if (player.isPlayingBackground()) {
            continuePlaying(changed);
        } else if (player.state() != State.IDLE) {
            handled = false;
        } else if (wanted != null && !handled) {
            start();
        }
    }

    private void continuePlaying(boolean changed) {
        if (wanted == null) {
            if (!fadingOut) player.fadeBackgroundOut(fadeOutSeconds);
            fadingOut = true;
        } else if (!wanted.contains(player.current().orElseThrow())) {
            start();
        } else {
            if (changed) player.updateBackground(wanted.tracks);
            if (fadingOut) player.fadeBackgroundIn(wanted.fadeSeconds);
            fadingOut = false;
            handled = true;
        }
    }

    private void start() {
        handled = true;
        fadingOut = false;
        player.playBackground(wanted.tracks, wanted.fadeSeconds);
    }
}
