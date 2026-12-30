package com.void2.simplemusicplayer.download;

import com.void2.simplemusicplayer.audio.AudioFileType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MediaLinkTest {
    @ParameterizedTest
    @ValueSource(strings = {"", "hello", "--exec=calc", "file:///etc/passwd", "ftp://example.com/a.ogg", "jar:file:/a!/b.ogg",
            "javascript:alert(1)", "https://", "https:///a.ogg", "https://example.com/a b"})
    void rejectsEverythingButWebAddresses(String text) {
        assertTrue(MediaLink.parse(text).isEmpty());
    }

    @Test
    void addsMissingScheme() {
        assertEquals("https://example.com/watch?v=1", MediaLink.parse(" example.com/watch?v=1 ").orElseThrow().uri().toString());
    }

    @Test
    void youTubeTracksAreNamedByTheirVideo() {
        for (String address : List.of("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=5", "https://youtu.be/dQw4w9WgXcQ?si=x",
                "https://music.youtube.com/watch?list=PL1&v=dQw4w9WgXcQ", "https://youtube.com/shorts/dQw4w9WgXcQ")) {
            assertEquals("dQw4w9WgXcQ", MediaLink.parse(address).orElseThrow().fileName(), address);
        }
        assertNotEquals("dQw4w9WgXcQ", MediaLink.parse("https://notyoutube.com/watch?v=dQw4w9WgXcQ").orElseThrow().fileName());
    }

    @Test
    void recognizesPlaylists() {
        assertTrue(MediaLink.parse("https://www.youtube.com/playlist?list=PLabc-123").orElseThrow().isPlaylist());
        assertTrue(MediaLink.parse("https://youtu.be/dQw4w9WgXcQ?list=PLabc").orElseThrow().isPlaylist());
        assertFalse(MediaLink.parse("https://www.youtube.com/watch?v=dQw4w9WgXcQ&playlist=1").orElseThrow().isPlaylist());
        assertFalse(MediaLink.parse("https://example.com/?list=PLabc").orElseThrow().isPlaylist());
    }

    @Test
    void recognizesSpotify() {
        String id = "4uLU6hMCjMI75M1A2tKUQC";
        for (String address : List.of("https://open.spotify.com/track/" + id + "?si=abc", "open.spotify.com/intl-de/track/" + id,
                "https://open.spotify.com/embed/track/" + id, "spotify:track:" + id)) {
            MediaLink link = MediaLink.parse(address).orElseThrow();
            assertEquals("https://open.spotify.com/track/" + id, link.uri().toString(), address);
            assertTrue(link.isSpotify() && link.isSpotifyTrack() && !link.isPlaylist(), address);
            assertEquals(id, link.fileName());
        }
        for (String kind : List.of("album", "playlist", "artist")) {
            assertTrue(MediaLink.parse("https://open.spotify.com/" + kind + "/" + id).orElseThrow().isPlaylist());
        }
        assertTrue(MediaLink.parse("https://spotify.link/AbC123").orElseThrow().isShortSpotify());
        MediaLink episode = MediaLink.parse("https://open.spotify.com/episode/" + id).orElseThrow();
        assertTrue(episode.isSpotify() && !episode.isPlaylist() && !episode.isSpotifyTrack());
        assertFalse(MediaLink.parse("https://example.com/?to=open.spotify.com/track/" + id).orElseThrow().isSpotify());
        assertTrue(MediaLink.parse("spotify:user:someone").isEmpty());
    }

    @Test
    void recognizesAudioFilesDespiteQueryAndCase() {
        MediaLink link = MediaLink.parse("http://example.com/dir/My%20Song.OGG?token=a.mp3#t").orElseThrow();
        assertEquals(AudioFileType.OGG, link.directType().orElseThrow());
        assertEquals("My Song", link.title());
        assertTrue(MediaLink.parse("https://example.com/watch?file=a.ogg").orElseThrow().directType().isEmpty());
    }

    @Test
    void fileNameIsStable() {
        String id = MediaLink.parse("https://example.com/песня.mp3").orElseThrow().fileName();
        assertTrue(id.matches("[0-9a-f]{16}"));
        assertEquals(id, MediaLink.parse("https://example.com/песня.mp3").orElseThrow().fileName());
        assertNotEquals(id, MediaLink.parse("https://example.com/other.mp3").orElseThrow().fileName());
    }
}
