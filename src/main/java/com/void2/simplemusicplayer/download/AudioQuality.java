package com.void2.simplemusicplayer.download;

/** How well downloaded music is stored. */
public enum AudioQuality {
    ECONOMY(8, 96),
    NORMAL(5, 160),
    HIGH(2, 256);

    /** Quality in the units of yt-dlp: 0 is the best, 10 the worst. */
    final int level;
    private final int kilobitsPerSecond;

    AudioQuality(int level, int kilobitsPerSecond) {
        this.level = level;
        this.kilobitsPerSecond = kilobitsPerSecond;
    }

    /** Approximate size of a file. */
    public double megabytes(double seconds) {
        return seconds * kilobitsPerSecond / 8 / 1000;
    }
}
