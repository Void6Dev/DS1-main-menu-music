package com.void2.simplemusicplayer.client;

import com.void2.simplemusicplayer.library.TrackSource;

/** What the player screen shows; kept while it is closed. */
public final class BrowseState {
    public boolean linkTab;
    public TrackSource source = TrackSource.ALL;
    public SortOrder sort = SortOrder.TITLE;
    public String search = "";
    public String link = "";
    public double trackScroll;
    public double sourceScroll;
    /** The user was asked once to install ffmpeg for files of other formats. */
    public boolean askedToConvert;
}
