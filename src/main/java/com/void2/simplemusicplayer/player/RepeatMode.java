package com.void2.simplemusicplayer.player;

/** The order matters: the state file stores the number of the mode. */
public enum RepeatMode {
    OFF, ALL, ONE;

    public RepeatMode next() {
        return values()[(ordinal() + 1) % values().length];
    }
}
