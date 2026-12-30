package com.void2.simplemusicplayer.library;

import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A playable file.
 *
 * @param key      path inside the music folder, or the file name for music of the game; playlists store it
 * @param title    full title, often "Artist - Song"
 * @param cover    picture of the track; it may not exist
 * @param modified last modification time in milliseconds; makes a replaced file a different track
 * @param added    when the file appeared on this computer, in milliseconds
 */
public record Track(String key, Path file, String title, Path cover, long modified, long added) {
    private static final Pattern ARTIST_AND_SONG = Pattern.compile("(.+?) [-–—] (.+)");

    /** Part of the title before the dash, empty if there is none. */
    public String artist() {
        Matcher matcher = ARTIST_AND_SONG.matcher(title);
        return matcher.matches() ? matcher.group(1) : "";
    }

    public String song() {
        Matcher matcher = ARTIST_AND_SONG.matcher(title);
        return matcher.matches() ? matcher.group(2) : title;
    }

    /** Compares identity, unlike {@link #equals}, which also notices a new title. */
    public boolean is(Track other) {
        return other != null && key.equals(other.key);
    }
}
