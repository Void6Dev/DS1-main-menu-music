package com.void2.simplemusicplayer.player;

import com.void2.simplemusicplayer.Await;
import com.void2.simplemusicplayer.audio.FakeOutput;
import com.void2.simplemusicplayer.audio.PlaybackSnapshot.State;
import com.void2.simplemusicplayer.library.Track;
import com.void2.simplemusicplayer.library.TrackSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

class MusicPlayerTest {
    @TempDir
    Path folder;

    private final FakeOutput output = new FakeOutput();
    private final BlockingQueue<Runnable> mainThread = new LinkedBlockingQueue<>();
    private int saves;
    private final List<Track> started = new ArrayList<>();
    private MusicPlayer player;
    private Track first;
    private Track second;
    private Track broken;

    @BeforeEach
    void createPlayer() throws IOException {
        first = copyTone("first");
        second = copyTone("second");
        broken = new Track("broken", Files.writeString(folder.resolve("broken.ogg"), "noise"), "broken", Path.of("cover.png"), 0, 0);
        player = new MusicPlayer(output, mainThread::add, PlayerSettings.DEFAULT.withVolume(0.5f), () -> saves++);
        player.onTrackStarted(started::add);
    }

    @AfterEach
    void close() {
        player.close();
    }

    private Track copyTone(String name) throws IOException {
        Path file = folder.resolve(name + ".ogg");
        try (InputStream tone = Objects.requireNonNull(getClass().getResourceAsStream("/audio/tone.ogg"))) {
            Files.copy(tone, file);
        }
        return new Track(name, file, name, Path.of("cover.png"), 0, 0);
    }

    private void runUntil(String what, BooleanSupplier condition) {
        Await.until(what, () -> {
            for (Runnable task = mainThread.poll(); task != null; task = mainThread.poll()) task.run();
            return condition.getAsBoolean();
        });
    }

    @Test
    void playsTheQueueAndStops() {
        player.setQueue(TrackSource.ALL, List.of(first, second));
        player.togglePlay();
        runUntil("the queue ends", () -> player.current().isEmpty());
        assertEquals(List.of(first, second), started);
        assertEquals(State.IDLE, player.state());
    }

    @Test
    void skipsBrokenFiles() {
        player.setQueue(TrackSource.ALL, List.of(broken, second));
        player.play(broken);
        runUntil("the failure shows up", () -> player.failedTrack().isPresent());
        assertEquals(broken, player.failedTrack().orElseThrow());
        runUntil("the queue ends", () -> player.current().isEmpty());
        assertEquals(List.of(broken, second), started);
        assertTrue(player.failedTrack().isEmpty(), "forgotten after a success");
    }

    @Test
    void givesUpIfNothingIsPlayable() {
        player.toggleShuffle();
        player.cycleRepeat();
        player.setQueue(TrackSource.ALL, List.of(broken));
        player.play(broken);
        runUntil("it gives up", () -> player.current().isEmpty());
        assertEquals(List.of(broken), started);
    }

    @Test
    void stopIsFinalEvenIfTheTrackHasJustEnded() {
        player.setQueue(TrackSource.ALL, List.of(first, second));
        player.play(first);
        Await.until("the end is reported but not handled yet", () -> !mainThread.isEmpty());
        player.stop();
        runUntil("events are handled", mainThread::isEmpty);
        assertEquals(List.of(first), started);
        assertTrue(player.current().isEmpty());
    }

    @Test
    void menuMusicLoopsAndGivesWayToTheUser() {
        player.setQueue(TrackSource.ALL, List.of(first, second));
        player.playBackground(List.of(first), 0);
        Await.until("it loops", () -> output.consumedFrames > 100_000);
        assertTrue(player.isPlayingBackground());
        assertTrue(started.isEmpty(), "menu music is not announced");

        player.play(second);
        assertFalse(player.isPlayingBackground());
        player.fadeBackgroundOut(0);
        runUntil("the user's track ends normally", () -> player.current().isEmpty());
    }

    @Test
    void fadedOutMenuMusicDoesNotStartTheQueue() {
        player.setQueue(TrackSource.ALL, List.of(first, second));
        player.playBackground(List.of(first), 0);
        player.fadeBackgroundOut(0.1f);
        runUntil("it is over", () -> player.current().isEmpty());
        assertTrue(started.isEmpty());
    }

    @Test
    void combinesAndSavesVolume() {
        player.setQueue(TrackSource.ALL, List.of(first));
        player.cycleRepeat();
        player.cycleRepeat();
        player.play(first);
        player.setVolume(0.8f);
        player.setOutputLevel(0.5f);
        Await.until("both levels apply", () -> Math.abs(output.gain - 0.4f) < 0.001f);
        player.toggleMute();
        Await.until("it is muted", () -> output.gain == 0f);
        assertEquals(PlayerSettings.DEFAULT.withVolume(0.8f).withMuted(true).withRepeat(RepeatMode.ONE), player.settings());
        player.setVolume(2f);
        assertEquals(PlayerSettings.DEFAULT.withRepeat(RepeatMode.ONE), player.settings());
        assertEquals(5, saves, "every change is saved");
    }

    @Test
    void anotherQueueDoesNotInterruptTheMusic() {
        player.play(first, TrackSource.FAVORITES, List.of(first));
        assertTrue(player.upcoming().isEmpty());
        player.setQueue(player.queueSource(), List.of(second, first));
        assertEquals(TrackSource.FAVORITES, player.queueSource());
        assertEquals(first, player.current().orElseThrow());
        player.setQueue(TrackSource.ALL, List.of(first, second));
        assertEquals(second, player.upcoming().orElseThrow());
        assertEquals(List.of(first), started);
    }

    @Test
    void backgroundMusicGoesOnWithoutAnEnd() {
        List<Track> background = new ArrayList<>();
        player.onBackgroundStarted(background::add);
        player.playBackground(List.of(first, broken, second), 0);
        runUntil("every playable track has played twice", () -> Collections.frequency(background, first) >= 2
                && Collections.frequency(background, second) >= 2);
        assertTrue(started.isEmpty());
        assertEquals(-1, player.lineupIndex(), "it is not in the user's queue");
        Track before = player.current().orElseThrow();
        player.next();
        assertTrue(player.isPlayingBackground());
        assertNotEquals(before, player.current().orElseThrow());
    }

    @Test
    void tracksFadeIntoEachOther() {
        player.setCrossfade(0.4f);
        player.setQueue(TrackSource.ALL, List.of(first, second));
        player.play(first);
        runUntil("the second track starts", () -> started.contains(second));
        assertEquals(State.LOADING, player.state());
        runUntil("the queue ends", () -> player.current().isEmpty());
        assertEquals(2, output.mostVoices, "both were heard at the same time");
        assertEquals(List.of(first, second), started);
    }

    @Test
    void tracksInLineStartAtOnceIfNothingPlays() {
        player.setQueue(TrackSource.ALL, List.of(first));
        player.playBackground(List.of(first), 0);
        player.playNext(second);
        assertEquals(List.of(second), started, "background music gives way");
        player.playLater(first);
        assertEquals(List.of(second), started);
        assertEquals(first, player.upcoming().orElseThrow());
        player.stop();
        player.togglePlay();
        assertEquals(List.of(second, first), started);
    }

    @Test
    void levelsTracks() {
        double[] gain = {0.5};
        player.setTrackGains(track -> gain[0]);
        player.playBackground(List.of(first), 0);
        Await.until("the gain applies", () -> output.gain == 0.25f);
        gain[0] = 1.5;
        player.updateTrackGain();
        Await.until("the measured gain applies", () -> output.gain == 0.75f);
    }

    @Test
    void soundSettingsReachTheDevice() {
        player.setQueue(TrackSource.ALL, List.of(first));
        player.setSpeed(9f);
        assertEquals(PlayerSettings.MAX_SPEED, player.settings().speed());
        player.play(first, 0.5);
        Await.until("the speed applies", () -> output.speed == PlayerSettings.MAX_SPEED);
    }
}
