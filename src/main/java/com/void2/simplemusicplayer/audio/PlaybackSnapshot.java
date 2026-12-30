package com.void2.simplemusicplayer.audio;

import com.void2.simplemusicplayer.Java17;

/** Immutable view of the engine that any thread may read. */
public record PlaybackSnapshot(long session, State state, double positionSeconds, double durationSeconds, float speed,
                               long capturedAtNanos) {
    public enum State { IDLE, LOADING, PLAYING, PAUSED }

    static PlaybackSnapshot of(long session, State state) {
        return new PlaybackSnapshot(session, state, 0, 0, 1f, System.nanoTime());
    }

    /** Position extrapolated to now, so that progress bars move smoothly between engine updates. */
    public double currentPositionSeconds() {
        double elapsed = state == State.PLAYING ? (System.nanoTime() - capturedAtNanos) * 1e-9 * speed : 0;
        return Java17.clamp(positionSeconds + elapsed, 0, Math.max(0, durationSeconds));
    }

    /** Played part of the track from 0 to 1. */
    public double currentFraction() {
        return durationSeconds > 0 ? currentPositionSeconds() / durationSeconds : 0;
    }
}
