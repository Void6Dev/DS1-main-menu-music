package com.void2.simplemusicplayer.download;

import com.void2.simplemusicplayer.audio.AudioFileType;

import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A checked http(s) address: an audio file, a page with a track, or a playlist of YouTube or Spotify. */
public record MediaLink(URI uri) {
    private static final Pattern MISSING_SCHEME = Pattern.compile("[\\w-]+(\\.[\\w-]+)+([:/?].*)?");
    private static final Pattern YOUTUBE_HOST = Pattern.compile("(.+\\.)?(youtube\\.com|youtu\\.be)");
    private static final Pattern YOUTUBE_VIDEO = Pattern.compile("(?:[?&]v=|youtu\\.be/|/shorts/|/live/)([\\w-]{11})(?![\\w-])");
    private static final Pattern PLAYLIST_PARAMETER = Pattern.compile("(^|&)list=[\\w-]+");
    private static final Pattern SPOTIFY_HOST = Pattern.compile("(open|play)\\.spotify\\.com");
    private static final Pattern SPOTIFY_SHORT_HOST = Pattern.compile("spotify(\\.app)?\\.link");
    private static final Pattern SPOTIFY_PAGE = Pattern.compile(
            "(?:(?:open|play)\\.spotify\\.com/(?:[\\w-]+/)*|spotify:)(track|album|playlist|artist)[/:]([A-Za-z0-9]{22})(?![A-Za-z0-9])");

    public static Optional<MediaLink> parse(String text) {
        String address = text.strip();
        // "Copy Spotify URI" gives such addresses.
        if (address.startsWith("spotify:")) return findSpotifyPage(address);
        if (MISSING_SCHEME.matcher(address).matches()) address = "https://" + address;
        try {
            URI uri = new URI(new URI(address).toASCIIString());
            boolean web = "https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme());
            if (!web || uri.getHost() == null) return Optional.empty();
            MediaLink link = new MediaLink(uri);
            return link.host(SPOTIFY_HOST) ? findSpotifyPage(address).or(() -> Optional.of(link)) : Optional.of(link);
        } catch (URISyntaxException e) {
            return Optional.empty();
        }
    }

    /** Looks for the address of a track or a playlist of Spotify in any text; it is returned without extra parameters. */
    static Optional<MediaLink> findSpotifyPage(String text) {
        Matcher page = SPOTIFY_PAGE.matcher(text);
        if (!page.find()) return Optional.empty();
        return Optional.of(new MediaLink(URI.create("https://open.spotify.com/" + page.group(1) + "/" + page.group(2))));
    }

    private boolean host(Pattern pattern) {
        return pattern.matcher(uri.getHost().toLowerCase(Locale.ROOT)).matches();
    }

    /** Format of the file behind the link, empty if the link is a page. */
    public Optional<AudioFileType> directType() {
        return uri.getPath() == null ? Optional.empty() : AudioFileType.of(uri.getPath());
    }

    private boolean isYouTube() {
        return host(YOUTUBE_HOST);
    }

    public boolean isSpotify() {
        return host(SPOTIFY_HOST) || isShortSpotify();
    }

    /** True for addresses that phones share; only the page behind them tells where they lead. */
    boolean isShortSpotify() {
        return host(SPOTIFY_SHORT_HOST);
    }

    boolean isSpotifyTrack() {
        return host(SPOTIFY_HOST) && uri.getPath().startsWith("/track/");
    }

    /** True if the link leads to many tracks that are imported together. */
    public boolean isPlaylist() {
        if (host(SPOTIFY_HOST)) return findSpotifyPage(uri.toString()).isPresent() && !isSpotifyTrack();
        return isYouTube() && uri.getRawQuery() != null && PLAYLIST_PARAMETER.matcher(uri.getRawQuery()).find();
    }

    /** Name of the file for the track; the same link always gives the same name. */
    public String fileName() {
        if (isSpotifyTrack()) return uri.getPath().substring("/track/".length());
        Matcher video = YOUTUBE_VIDEO.matcher(uri.toString());
        return isYouTube() && video.find() ? video.group(1) : hash();
    }

    private String hash() {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(uri.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash, 0, 8);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Every Java runtime has SHA-256", e);
        }
    }

    /** Readable name taken from the last part of the path. */
    public String title() {
        String path = uri.getPath();
        String name = path.substring(path.lastIndexOf('/') + 1);
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }
}
