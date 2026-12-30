package com.void2.simplemusicplayer.download;

/** Keeps hour-long mixes out of imported playlists. */
public enum LengthLimit {
    NONE(Integer.MAX_VALUE),
    MINUTES_10(10),
    MINUTES_20(20),
    MINUTES_60(60);

    private final int minutes;

    LengthLimit(int minutes) {
        this.minutes = minutes;
    }

    /** Tracks of unknown length are allowed. */
    public boolean allows(RemoteTrack track) {
        return track.seconds() <= minutes * 60.0;
    }
}
