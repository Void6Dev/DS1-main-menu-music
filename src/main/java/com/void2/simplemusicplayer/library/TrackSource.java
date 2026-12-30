package com.void2.simplemusicplayer.library;

/**
 * A list of tracks that can be opened and played.
 *
 * @param playlistId set only for {@link Kind#PLAYLIST}
 */
public record TrackSource(Kind kind, String playlistId) {
    public enum Kind { ALL, FAVORITES, GAME_MUSIC, PLAYLIST }

    public static final TrackSource ALL = new TrackSource(Kind.ALL, "");
    public static final TrackSource FAVORITES = new TrackSource(Kind.FAVORITES, "");
    public static final TrackSource GAME_MUSIC = new TrackSource(Kind.GAME_MUSIC, "");

    public static TrackSource of(Playlist playlist) {
        return new TrackSource(Kind.PLAYLIST, playlist.id());
    }
}
