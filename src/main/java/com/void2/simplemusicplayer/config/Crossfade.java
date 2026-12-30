package com.void2.simplemusicplayer.config;

/** How long the end of a track and the beginning of the next one are heard together. */
public enum Crossfade {
    OFF(0),
    SECONDS_2(2),
    SECONDS_4(4),
    SECONDS_8(8);

    private final int seconds;

    Crossfade(int seconds) {
        this.seconds = seconds;
    }

    public int seconds() {
        return seconds;
    }
}
