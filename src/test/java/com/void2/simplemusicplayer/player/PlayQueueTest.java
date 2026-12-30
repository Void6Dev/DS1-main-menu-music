package com.void2.simplemusicplayer.player;

import com.void2.simplemusicplayer.library.Track;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class PlayQueueTest {
    private static final Track A = track("a");
    private static final Track B = track("b");
    private static final Track C = track("c");
    private static final Track D = track("d");
    private static final Track E = track("e");
    private static final List<Track> TWENTY = IntStream.range(0, 20).mapToObj(number -> track("t" + number)).toList();

    private final PlayQueue queue = new PlayQueue(new Random(1));

    static Track track(String name) {
        return new Track(name, Path.of(name + ".ogg"), name, Path.of("cover.png"), 0, 0);
    }

    @BeforeEach
    void fill() {
        queue.setTracks(List.of(A, B, C));
    }

    @Test
    void emptyQueueHasNothingToPlay() {
        queue.setTracks(List.of());
        for (RepeatMode mode : RepeatMode.values()) {
            queue.setRepeat(mode);
            assertTrue(queue.advance().isEmpty());
            assertTrue(queue.next().isEmpty());
            assertTrue(queue.previous().isEmpty());
        }
    }

    @Test
    void knowsWhatFollows() {
        queue.select(B);
        assertEquals(C, queue.upcoming().orElseThrow());
        queue.select(C);
        assertTrue(queue.upcoming().isEmpty());
        queue.setRepeat(RepeatMode.ALL);
        assertEquals(A, queue.upcoming().orElseThrow());
        queue.setRepeat(RepeatMode.ONE);
        assertTrue(queue.upcoming().isEmpty());

        queue.setRepeat(RepeatMode.OFF);
        queue.setShuffle(true);
        Track upcoming = queue.upcoming().orElseThrow();
        queue.setTracks(List.of(A, B, C));
        assertEquals(upcoming, queue.upcoming().orElseThrow(), "the same contents are not shuffled again");
        assertEquals(upcoming, queue.advance().orElseThrow());
    }

    @Test
    void advancesInOrderAndStops() {
        queue.select(A);
        assertEquals(B, queue.advance().orElseThrow());
        assertEquals(C, queue.advance().orElseThrow());
        assertTrue(queue.advance().isEmpty());
        assertEquals(C, queue.current().orElseThrow());
    }

    @Test
    void repeatAllWrapsAround() {
        queue.setRepeat(RepeatMode.ALL);
        queue.select(C);
        assertEquals(A, queue.advance().orElseThrow());
        assertEquals(C, queue.previous().orElseThrow());
    }

    @Test
    void repeatOneHoldsTheTrackButNotTheUser() {
        queue.setRepeat(RepeatMode.ONE);
        assertEquals(A, queue.advance().orElseThrow(), "nothing selected yet");
        assertEquals(A, queue.advance().orElseThrow());
        assertEquals(B, queue.next().orElseThrow());
    }

    @Test
    void shuffleCoversEveryTrackBeforeRepeating() {
        List<Track> many = new ArrayList<>();
        for (int i = 0; i < 20; i++) many.add(track("t" + i));
        queue.setTracks(many);
        queue.setShuffle(true);
        queue.setRepeat(RepeatMode.ALL);
        queue.select(many.get(7));

        List<Track> played = new ArrayList<>(List.of(many.get(7)));
        for (int i = 1; i < 20; i++) played.add(queue.advance().orElseThrow());
        assertEquals(20, new HashSet<>(played).size());
        assertNotEquals(played.get(played.size() - 1), queue.advance().orElseThrow(), "no immediate repeat in the next round");
    }

    private List<Track> playToTheEnd() {
        List<Track> played = new ArrayList<>();
        for (Optional<Track> next = queue.advance(); next.isPresent(); next = queue.advance()) played.add(next.get());
        return played;
    }

    @Test
    void choosingAShuffledTrackSkipsNothing() {
        queue.setTracks(TWENTY);
        queue.setShuffle(true);
        queue.select(TWENTY.get(3));
        assertEquals(19, new HashSet<>(playToTheEnd()).size(), "everything else follows");

        queue.select(TWENTY.get(8));
        assertEquals(19, new HashSet<>(playToTheEnd()).size(), "a new round begins after the end");

        queue.select(TWENTY.get(1));
        Track second = queue.advance().orElseThrow();
        Track chosen = queue.lineup().get(10).track();
        queue.select(chosen);
        assertEquals(second, queue.previous().orElseThrow(), "the way back is what was played");
        assertEquals(chosen, queue.next().orElseThrow());
        assertEquals(17, new HashSet<>(playToTheEnd()).size());
    }

    @Test
    void shuffledQueueTakesOverChanges() {
        queue.setTracks(TWENTY);
        queue.setShuffle(true);
        List<Track> played = new ArrayList<>();
        for (int i = 0; i < 5; i++) played.add(queue.next().orElseThrow());
        List<Track> changed = new ArrayList<>(TWENTY);
        changed.remove(played.get(1));
        changed.add(A);
        Collections.reverse(changed);
        queue.updateTracks(changed);

        assertEquals(played.get(played.size() - 1), queue.current().orElseThrow());
        List<Track> rest = playToTheEnd();
        assertEquals(16, rest.size());
        assertTrue(rest.contains(A), "the new track is mixed in");
        assertTrue(Collections.disjoint(rest, played), "nothing plays twice");
    }

    @Test
    void tracksInLineComeFirstAndPlayOnce() {
        queue.select(A);
        queue.addLast(C);
        queue.addLast(D);
        queue.addNext(D);
        assertEquals(List.of(A, D, C, D, B, C), queue.lineup().stream().map(PlayQueue.Entry::track).toList());
        assertEquals(0, queue.currentIndex());
        assertEquals(D, queue.upcoming().orElseThrow());

        assertEquals(D, queue.advance().orElseThrow());
        assertEquals(1, queue.currentIndex());
        assertEquals(D, queue.current().orElseThrow());
        assertEquals(A, queue.previous().orElseThrow());
        assertEquals(List.of(C, D, B, C), playToTheEnd());
        assertEquals(C, queue.current().orElseThrow());
    }

    @Test
    void placesOfTheLineupCanBeChosenAndRemoved() {
        queue.select(A);
        queue.addLast(D);
        queue.addLast(E);
        PlayQueue.Entry first = queue.lineup().get(1);
        PlayQueue.Entry second = queue.lineup().get(2);
        assertTrue(queue.select(second));
        assertEquals(E, queue.current().orElseThrow());
        assertFalse(queue.select(second), "the lineup has changed");

        queue.remove(queue.lineup().get(1));
        assertEquals(5, queue.size(), "the current track cannot be taken out");
        queue.remove(first);
        queue.remove(queue.lineup().get(2));
        assertEquals(List.of(B, C), playToTheEnd());
        assertTrue(queue.select(queue.lineup().get(0)));
        assertEquals(A, queue.current().orElseThrow());
    }

    @Test
    void deletedTracksLeaveTheLine() {
        queue.addLast(D);
        queue.addLast(E);
        queue.refreshExtras(track -> track.equals(D) ? Optional.empty() : Optional.of(track));
        assertEquals(E, queue.upcoming().orElseThrow());
    }

    @Test
    void shuffledPreviousReturnsToWhatWasPlayed() {
        queue.setShuffle(true);
        Track first = queue.next().orElseThrow();
        Track second = queue.next().orElseThrow();
        assertNotEquals(first, second);
        assertEquals(first, queue.previous().orElseThrow());
    }

    @Test
    void refreshKeepsTheCurrentTrack() {
        queue.select(B);
        queue.setTracks(List.of(track("0"), A, B, C));
        assertEquals(B, queue.current().orElseThrow());
        assertEquals(C, queue.next().orElseThrow());

        queue.setTracks(List.of(A, B));
        assertTrue(queue.current().isEmpty(), "the playing file was deleted");
        assertEquals(A, queue.next().orElseThrow());
    }
}
