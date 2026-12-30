package com.void2.simplemusicplayer.config;

import com.void2.simplemusicplayer.library.TrackSource;
import com.void2.simplemusicplayer.library.TrackSource.Kind;

import java.util.Locale;

/**
 * What the user has chosen for a {@link Situation}: a list of tracks, a single track or nothing.
 *
 * @param source null unless a list is chosen
 * @param track  key of the track, empty unless a single track is chosen
 */
public record MusicChoice(TrackSource source, String track) {
    public static final MusicChoice NOTHING = new MusicChoice(null, "");

    public static MusicChoice of(TrackSource source) {
        return new MusicChoice(source, "");
    }

    public static MusicChoice of(String track) {
        return new MusicChoice(null, track);
    }

    /** Reads what {@link #format} has written. Version 1.0.0 only knew keys of tracks. */
    public static MusicChoice parse(String text) {
        for (Kind kind : Kind.values()) {
            String prefix = prefix(kind);
            if (text.startsWith(prefix)) return of(new TrackSource(kind, text.substring(prefix.length())));
        }
        return of(text);
    }

    public String format() {
        return source == null ? track : prefix(source.kind()) + source.playlistId();
    }

    public boolean isNothing() {
        return source == null && track.isEmpty();
    }

    private static String prefix(Kind kind) {
        return kind.name().toLowerCase(Locale.ROOT) + ":";
    }
}
