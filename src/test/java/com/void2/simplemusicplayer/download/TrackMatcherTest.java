package com.void2.simplemusicplayer.download;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class TrackMatcherTest {
    private static RemoteTrack track(String title, String author, double seconds) {
        return new RemoteTrack(title, author, seconds, MediaLink.parse("https://example.com/").orElseThrow());
    }

    private static String best(RemoteTrack wanted, RemoteTrack... found) {
        return TrackMatcher.best(wanted, List.of(found)).map(RemoteTrack::title).orElse("nothing");
    }

    @Test
    void picksTheRecordingWithTheRightLength() {
        // Real answers of YouTube.
        assertEquals("Rick Astley - Never Gonna Give You Up (Official Video) (4K Remaster)", best(
                track("Never Gonna Give You Up - 2022 Remaster", "Rick Astley", 213.56),
                track("Never Gonna Give You Up 10 HOURS", "10HOURSCHALLENGE", 36000),
                track("Rick Astley - Never Gonna Give You Up (Countdown, 1987)", "Countdown", 228),
                track("Rick Astley - Never Gonna Give You Up (Official Video) (4K Remaster)", "Rick Astley", 214),
                track("Rick Astley - Never gonna give you up (Lyrics)", "David Tunes", 214)));
    }

    @Test
    void tellsVersionsApart() {
        RemoteTrack studio = track("Numb", "Linkin Park", 187);
        RemoteTrack live = track("Linkin Park - Numb (Live)", "Linkin Park", 187);
        RemoteTrack slowed = track("Numb (slowed + reverb)", "someone", 190);
        assertEquals("Numb", best(studio, live, slowed, track("Numb", "Linkin Park", 187)));
        assertEquals("nothing", best(studio, live, slowed), "better nothing than another version");
        assertEquals("Linkin Park - Numb (Live)", best(track("Numb - Live", "Linkin Park", 187), track("Numb", "Linkin Park", 187), live));
    }

    @Test
    void refusesOtherSongs() {
        RemoteTrack wanted = track("Together Forever", "Rick Astley", 205);
        assertEquals("nothing", best(wanted, track("Together Again", "Rick Astley", 205)));
        assertEquals("nothing", best(wanted, track("Together Forever", "Rick Astley", 260)));
        assertEquals(Optional.empty(), TrackMatcher.best(wanted, List.of()));
    }

    @Test
    void understandsOtherAlphabetsAndAccents() {
        assertEquals("Кино - Группа крови (HD)", best(track("Группа крови", "Кино", 285), track("Кино - Группа крови (HD)", "Moroz Records", 287)));
        assertEquals("КИНО Группа крови", best(track("Группа крови", "Kino", 285), track("КИНО Группа крови", "Moroz", 286)));
        assertEquals("Déjà Vu", best(track("Deja vu", "Beyonce", 240), track("Déjà Vu", "Beyoncé", 240)));
        assertEquals("Dont Stop", best(track("Don't Stop (feat. TJR)", "Pitbull", 206), track("Dont Stop", "Pitbull", 206)));
    }

    @Test
    void searchesWithoutTheNotesOfSpotify() {
        assertEquals("Duran Duran - Hungry Like the Wolf", TrackMatcher.query(track("Hungry Like the Wolf - 2009 Remaster", "Duran Duran", 220)));
        assertEquals("Pitbull - Don't Stop the Party", TrackMatcher.query(track("Don't Stop the Party (feat. TJR)", "Pitbull, TJR", 206)));
        assertEquals("A - Song (Remix)", TrackMatcher.query(track("Song (Remix) [Remastered 2011]", "A", 1)));
        assertEquals("A - Remaster", TrackMatcher.query(track("Remaster", "A", 1)));
    }
}
