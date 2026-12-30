package com.void2.simplemusicplayer.client;

/** Order of the tracks in every list except the playlists of the user, which have an order of their own. */
public enum SortOrder {
    TITLE, TITLE_REVERSED, NEWEST, DURATION;

    public SortOrder next() {
        return values()[(ordinal() + 1) % values().length];
    }
}
