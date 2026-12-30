package com.void2.simplemusicplayer.download;

/**
 * A track somewhere on the web.
 *
 * @param author  artist or channel, empty if unknown
 * @param seconds length, 0 if unknown
 */
public record RemoteTrack(String title, String author, double seconds, MediaLink link) {}
