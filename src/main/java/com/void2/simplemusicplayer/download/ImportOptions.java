package com.void2.simplemusicplayer.download;

/**
 * What the user wants downloaded music to be like.
 *
 * @param normalize     make all tracks equally loud
 * @param artistInTitle write "Artist - Song" even if the site keeps them apart
 * @param playlistIcon  turn the picture of an imported playlist into its icon
 */
public record ImportOptions(AudioQuality quality, boolean normalize, CoverStyle covers, boolean artistInTitle, boolean playlistIcon) {}
