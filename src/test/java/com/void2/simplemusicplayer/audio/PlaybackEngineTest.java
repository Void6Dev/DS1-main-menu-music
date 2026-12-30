package com.void2.simplemusicplayer.audio;

import com.void2.simplemusicplayer.Await;
import com.void2.simplemusicplayer.audio.PlaybackSnapshot.State;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

class PlaybackEngineTest {
    private static final Path TONE = DecoderTest.tone(AudioFileType.OGG);

    private final FakeOutput output = new FakeOutput();
    private final List<Long> ending = new CopyOnWriteArrayList<>();
    private final List<Long> finished = new CopyOnWriteArrayList<>();
    private final List<Long> failed = new CopyOnWriteArrayList<>();
    private final PlaybackEngine engine = new PlaybackEngine(output, new PlaybackEngine.Listener() {
        @Override
        public void onEnding(long session) {
            ending.add(session);
        }

        @Override
        public void onFinished(long session) {
            finished.add(session);
        }

        @Override
        public void onFailed(long session, Exception cause) {
            failed.add(session);
        }
    });

    @AfterEach
    void close() {
        engine.close();
        assertFalse(output.open, "the device is released");
    }

    private void awaitState(State state) {
        Await.until("the state is " + state, () -> engine.snapshot().state() == state);
    }

    @Test
    void playsToTheEndExactlyOnce() {
        long session = engine.play(TONE, 0, false, 0, 1);
        assertEquals(State.LOADING, engine.snapshot().state(), "visible to the caller at once");
        Await.until("the track finishes", () -> !finished.isEmpty());
        assertEquals(List.of(session), finished);
        assertEquals(88200, output.consumedFrames, 100);
        assertEquals(State.IDLE, engine.snapshot().state());
    }

    @Test
    void loopsWithoutFinishing() {
        engine.play(TONE, 0, true, 0, 1);
        Await.until("the track has played twice", () -> output.consumedFrames > 2 * 88200);
        assertTrue(finished.isEmpty());
        assertEquals(State.PLAYING, engine.snapshot().state());
    }

    @Test
    void pausesSeeksAndResumes() {
        engine.play(TONE, 0, true, 0, 1);
        awaitState(State.PLAYING);
        engine.pause(0);
        awaitState(State.PAUSED);

        engine.seek(1);
        Await.until("the position changes", () -> engine.snapshot().positionSeconds() == 1);
        long consumed = output.consumedFrames;
        engine.setGain(0.5f);
        Await.until("the gain changes", () -> output.gain == 0.5f);
        assertEquals(consumed, output.consumedFrames, "nothing plays while paused");
        assertEquals(1, engine.snapshot().currentPositionSeconds());

        engine.resume(0);
        Await.until("playback goes on", () -> output.consumedFrames > consumed);
    }

    @Test
    void stopSilencesEventsOfTheOldSession() throws InterruptedException {
        engine.play(TONE, 0, false, 0, 1);
        awaitState(State.PLAYING);
        engine.stop();
        assertEquals(State.IDLE, engine.snapshot().state());
        Thread.sleep(100);
        assertTrue(finished.isEmpty());
        assertTrue(failed.isEmpty());
    }

    @Test
    void rapidSkippingPlaysOnlyTheLastTrack() {
        long last = 0;
        for (int i = 0; i < 50; i++) last = engine.play(TONE, 0, false, 0, 1);
        Await.until("the track finishes", () -> !finished.isEmpty());
        assertEquals(List.of(last), finished);
    }

    @Test
    void fadesInAndOut() {
        engine.play(TONE, 0, true, 0.3f, 1);
        Await.until("the fade starts", () -> output.gain > 0 && output.gain < 0.9f);
        Await.until("full volume is reached", () -> output.gain == 1f);
        engine.fadeOut(0.2f);
        Await.until("the session ends in silence", () -> !finished.isEmpty());
        assertEquals(0f, output.gain);
    }

    @Test
    void fadeInCancelsFadeOut() throws InterruptedException {
        engine.play(TONE, 0, true, 0, 1);
        awaitState(State.PLAYING);
        engine.fadeOut(0.5f);
        Await.until("it gets quieter", () -> output.gain < 0.9f);
        engine.fadeIn(0.1f);
        Await.until("full volume is reached", () -> output.gain == 1f);
        Thread.sleep(600);
        assertTrue(finished.isEmpty());
    }

    @Test
    void fadeOutOfPausedTrackEndsIt() {
        engine.play(TONE, 0, true, 0, 1);
        awaitState(State.PLAYING);
        engine.pause(0);
        awaitState(State.PAUSED);
        engine.fadeOut(60);
        Await.until("the session ends", () -> !finished.isEmpty());
    }

    @Test
    void keepsPositionWhenTheDeviceChanges() {
        engine.play(TONE, 0, true, 0, 1);
        awaitState(State.PLAYING);
        engine.pause(0);
        awaitState(State.PAUSED);
        engine.seek(1.5);
        Await.until("the position changes", () -> engine.snapshot().positionSeconds() == 1.5);
        engine.reopenOutput();
        Await.until("the device is reopened", () -> output.openings == 2);
        engine.setGain(0.25f);
        Await.until("the engine still works", () -> output.gain == 0.25f);
        assertEquals(State.PAUSED, engine.snapshot().state());
        assertEquals(1.5, engine.snapshot().positionSeconds(), 0.001);
    }

    @Test
    void fadesOneTrackIntoAnother() {
        engine.play(TONE, 0, true, 0, 1);
        awaitState(State.PLAYING);
        long second = engine.play(TONE, 0, true, 0.3f, 1);
        Await.until("both are heard", () -> output.voices.size() == 2 && output.voices.get(output.voices.size() - 1).gain > 0.1f);
        assertTrue(output.voices.get(0).gain < 1f, "the old track gets quieter");
        assertEquals(second, engine.snapshot().session());
        Await.until("only the new one is left", () -> output.voices.size() == 1 && output.voices.get(0).gain == 1f);
        assertTrue(finished.isEmpty(), "the end of the old track is nobody's business");

        engine.play(TONE, 0, true, 0.3f, 1);
        Await.until("both are heard", () -> output.voices.size() == 2);
        engine.stop();
        Await.until("both are silent", () -> output.voices.isEmpty());
    }

    @Test
    void announcesTheEndInTimeForTheNextTrack() {
        engine.setCrossfade(0.5f);
        long looping = engine.play(TONE, 0, true, 0, 1);
        Await.until("it has played twice", () -> output.consumedFrames > 2 * 88200);
        assertFalse(ending.contains(looping));
        long session = engine.play(TONE, 0.5, false, 0, 1);
        Await.until("the end is near", () -> ending.contains(session));
        assertEquals(1.5, engine.snapshot().positionSeconds(), 0.2);
        Await.until("it ends anyway", () -> finished.contains(session));
        assertEquals(List.of(session), ending, "announced once");
    }

    @Test
    void pausesAndResumesSoftly() {
        engine.play(TONE, 0, true, 0, 1);
        awaitState(State.PLAYING);
        engine.pause(0.2f);
        awaitState(State.PAUSED);
        Await.until("it gets quieter", () -> output.gain < 0.9f);
        Await.until("it is silent", () -> output.gain == 0f);
        assertTrue(finished.isEmpty(), "a pause is not the end");
        engine.resume(0.2f);
        awaitState(State.PLAYING);
        Await.until("full volume is reached", () -> output.gain == 1f);
    }

    @Test
    void everyTrackHasItsOwnGain() {
        engine.setGain(0.5f);
        engine.play(TONE, 0, true, 0, 0.5f);
        awaitState(State.PLAYING);
        Await.until("both gains apply", () -> output.gain == 0.25f);
        engine.setTrackGain(1.5f);
        Await.until("it changes smoothly", () -> output.gain > 0.3f && output.gain < 0.7f);
        Await.until("it is reached", () -> output.gain == 0.75f);
    }

    @Test
    void startsInTheMiddle() {
        engine.play(TONE, 0.75, false, 0, 1);
        Await.until("the track finishes", () -> !finished.isEmpty());
        assertEquals(88200 / 4.0, output.consumedFrames, 200);
    }

    @Test
    void speedSurvivesTheNextTrack() {
        engine.setSpeed(1.5f);
        engine.play(TONE, 0, true, 0, 1);
        awaitState(State.PLAYING);
        Await.until("the speed is applied", () -> output.speed == 1.5f);
        assertEquals(1.5f, engine.snapshot().speed());
        engine.play(TONE, 0, true, 0, 1);
        engine.setSpeed(0.5f);
        Await.until("the speed changes", () -> output.speed == 0.5f);
    }

    @Test
    void reportsFailuresAndStaysUsable() {
        long missing = engine.play(Path.of("missing.ogg"), 0, false, 0, 1);
        Await.until("the failure is reported", () -> failed.contains(missing));
        output.unavailable = true;
        long silent = engine.play(TONE, 0, false, 0, 1);
        Await.until("the missing device is reported", () -> failed.contains(silent));
        output.unavailable = false;
        long session = engine.play(TONE, 0, false, 0, 1);
        Await.until("the next track plays", () -> finished.contains(session));
    }
}
