package com.void2.simplemusicplayer.download;

import java.util.List;

/**
 * A playlist, an album or the best songs of an artist.
 *
 * @param cover    address of its picture, empty if there is none
 * @param complete false if the site has more tracks than it shows
 */
public record RemotePlaylist(MediaLink link, String name, String cover, List<RemoteTrack> tracks, boolean complete) {
    public RemotePlaylist {
        tracks = List.copyOf(tracks);
    }
}
