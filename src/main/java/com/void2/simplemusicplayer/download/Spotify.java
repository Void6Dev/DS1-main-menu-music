package com.void2.simplemusicplayer.download;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.void2.simplemusicplayer.download.DownloadException.Reason;

import java.net.URI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Finds out what is behind a link to Spotify from the pages made for embedding into other sites. They need no account,
 * but show at most {@link #MAX_TRACKS} tracks and no private playlists. The music itself is protected and is not taken
 * from there, see {@link TrackMatcher}.
 */
final class Spotify {
    static final int MAX_TRACKS = 100;
    static final URI SITE = URI.create("https://open.spotify.com");

    private static final long MAX_PAGE_BYTES = 8L << 20;
    private static final int GOOD_COVER_SIZE = 300;
    private static final Pattern DATA = Pattern.compile("<script id=\"__NEXT_DATA__\"[^>]*>(.*?)</script>", Pattern.DOTALL);
    private static final Gson GSON = new Gson();

    private record Artist(String name) {}

    private record Item(String uri, String title, String subtitle, double duration) {}

    private record Image(String url, int maxWidth) {}

    private record Look(List<Image> image) {}

    /** The part of a page that describes a track or a list; lengths are in milliseconds. */
    private record Entity(String name, List<Artist> artists, double duration, List<Item> trackList, Look visualIdentity) {}

    /** @param cover address of the album cover, empty if there is none */
    record Song(RemoteTrack track, String cover) {}

    private final HttpFetcher http;
    private final URI site;

    /** @param site {@link #SITE}, or a stand-in for tests */
    Spotify(HttpFetcher http, URI site) {
        this.http = http;
        this.site = site;
    }

    /** Follows a short address from a phone. */
    MediaLink resolve(MediaLink link) throws DownloadException, InterruptedException {
        // These pages redirect with a script, so the address has to be found in their text.
        String page = http.downloadText(link.uri(), MAX_PAGE_BYTES).replace("\\/", "/").replace("%2F", "/").replace("%3A", ":");
        return MediaLink.findSpotifyPage(page).orElseThrow(() -> new DownloadException(Reason.NOT_FOUND, link.uri().toString()));
    }

    RemotePlaylist readPlaylist(MediaLink link) throws DownloadException, InterruptedException {
        Entity entity = read(link);
        List<RemoteTrack> tracks = new ArrayList<>();
        for (Item item : Objects.requireNonNullElse(entity.trackList(), List.<Item>of())) {
            if (item.uri() == null || item.title() == null) continue;
            // Podcast episodes have other addresses and are left out.
            MediaLink.parse(item.uri()).filter(MediaLink::isSpotifyTrack).ifPresent(track -> tracks.add(
                    new RemoteTrack(item.title(), plain(item.subtitle()), item.duration() / 1000, track)));
        }
        return new RemotePlaylist(link, plain(entity.name()), cover(entity), tracks, tracks.size() < MAX_TRACKS);
    }

    Song readSong(MediaLink link) throws DownloadException, InterruptedException {
        Entity entity = read(link);
        String artists = entity.artists() == null ? "" : entity.artists().stream().map(Artist::name).collect(Collectors.joining(", "));
        return new Song(new RemoteTrack(plain(entity.name()), artists, entity.duration() / 1000, link), cover(entity));
    }

    private Entity read(MediaLink link) throws DownloadException, InterruptedException {
        if (MediaLink.findSpotifyPage(link.uri().toString()).isEmpty()) {
            throw new DownloadException(Reason.UNSUPPORTED, link.uri().toString());
        }
        return parse(http.downloadText(site.resolve("/embed" + link.uri().getPath()), MAX_PAGE_BYTES));
    }

    private static Entity parse(String page) throws DownloadException {
        Matcher data = DATA.matcher(page);
        if (!data.find()) throw new DownloadException(Reason.TOOL_FAILED, "Unknown page format of Spotify");
        try {
            JsonObject content = child(child(JsonParser.parseString(data.group(1)).getAsJsonObject(), "props"), "pageProps");
            JsonObject entity = child(child(child(content, "state"), "data"), "entity");
            if (entity.has("name")) return GSON.fromJson(entity, Entity.class);
            // Pages of missing and private playlists have a status and a message instead.
            String message = content.has("title") ? content.get("title").getAsString() : "";
            throw new DownloadException(content.has("status") ? Reason.NOT_FOUND : Reason.TOOL_FAILED, message);
        } catch (RuntimeException e) {
            throw new DownloadException(Reason.TOOL_FAILED, "Unknown page format of Spotify", e);
        }
    }

    /** Empty if there is no such object. */
    private static JsonObject child(JsonObject parent, String name) {
        JsonElement child = parent.get(name);
        return child != null && child.isJsonObject() ? child.getAsJsonObject() : new JsonObject();
    }

    /** The smallest picture that is still good enough. */
    private static String cover(Entity entity) {
        if (entity.visualIdentity() == null || entity.visualIdentity().image() == null) return "";
        List<Image> images = entity.visualIdentity().image().stream().filter(image -> image.url() != null)
                .sorted(Comparator.comparingInt(Image::maxWidth)).toList();
        Optional<Image> good = images.stream().filter(image -> image.maxWidth() >= GOOD_COVER_SIZE).findFirst();
        return good.map(Image::url).orElse(images.isEmpty() ? "" : images.get(images.size() - 1).url());
    }

    /** Spotify joins artists with non-breaking spaces, which the font of the game does not have. */
    private static String plain(String text) {
        return text == null ? "" : text.replace('\u00a0', ' ').strip();
    }
}
