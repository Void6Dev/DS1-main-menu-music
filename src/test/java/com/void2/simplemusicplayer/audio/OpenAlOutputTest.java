package com.void2.simplemusicplayer.audio;

import com.void2.simplemusicplayer.Await;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

/** Runs the real output on OpenAL's null driver, which consumes audio in real time without a sound card. */
class OpenAlOutputTest {
    private final List<Long> finished = new CopyOnWriteArrayList<>();
    private final List<Exception> failures = new CopyOnWriteArrayList<>();

    @Test
    void playsInRealTimeAndSurvivesSeekPauseAndDeviceChange() throws InterruptedException {
        try (PlaybackEngine engine = new PlaybackEngine(new OpenAlOutput(() -> "No such device"), new PlaybackEngine.Listener() {
            @Override
            public void onEnding(long session) {}

            @Override
            public void onFinished(long session) {
                finished.add(session);
            }

            @Override
            public void onFailed(long session, Exception cause) {
                failures.add(cause);
            }
        })) {
            engine.play(DecoderTest.tone(AudioFileType.OGG), 0, false, 0, 1);
            Await.until("it has played for a while", () -> engine.snapshot().positionSeconds() > 0.3);
            assertTrue(engine.snapshot().positionSeconds() < 0.6, "the position follows the ear, not the decoder");

            engine.pause(0);
            Await.until("it is paused", () -> engine.snapshot().state() == PlaybackSnapshot.State.PAUSED);
            engine.seek(1.2);
            engine.setGain(0.5f);
            Thread.sleep(200);
            assertEquals(1.2, engine.snapshot().positionSeconds(), 0.01, "a seek while paused stays in place");

            engine.resume(0);
            engine.reopenOutput();
            Await.until("it goes on from there", () -> engine.snapshot().positionSeconds() > 1.3);
            assertTrue(engine.snapshot().positionSeconds() < 1.6);

            long start = System.nanoTime();
            Await.until("the track ends", () -> !finished.isEmpty());
            assertTrue((System.nanoTime() - start) * 1e-9 < 1.5);
        }
        assertEquals(List.of(), failures);
        assertEquals(1, finished.size());
    }
}
