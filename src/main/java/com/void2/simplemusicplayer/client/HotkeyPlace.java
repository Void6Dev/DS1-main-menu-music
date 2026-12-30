package com.void2.simplemusicplayer.client;

/** Where a hotkey works. */
public interface HotkeyPlace {
    boolean isActive();

    /** True if one key cannot have a meaning in both places. */
    boolean overlaps(HotkeyPlace other);

    /** True if the hotkey works together with the ones of the game itself. */
    boolean isInWorld();
}
