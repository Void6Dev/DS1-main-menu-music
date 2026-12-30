package com.void2.simplemusicplayer.download;

/** How covers are stored and shown. A cover made of large pixels takes about 1.5 KB, a sharp one about 100 KB. */
public enum CoverStyle {
    NONE(0),
    /** One pixel of the cover is one pixel of the interface: the player shows covers in this size. */
    LARGE_PIXELS(24),
    SMALL_PIXELS(48),
    SHARP(256);

    private final int size;

    CoverStyle(int size) {
        this.size = size;
    }

    /** Side of the square in pixels, 0 for no cover. */
    public int size() {
        return size;
    }
}
