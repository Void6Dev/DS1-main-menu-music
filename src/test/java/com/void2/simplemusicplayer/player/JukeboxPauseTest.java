package com.void2.simplemusicplayer.player;

import com.void2.simplemusicplayer.Await;
import com.void2.simplemusicplayer.audio.FakeOutput;
import com.void2.simplemusicplayer.audio.PlaybackSnapshot.State;
import com.void2.simplemusicplayer.library.Track;
import com.void2.simplemusicplayer.library.TrackSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

import static org.junit.jupiter.api.Assertions.*;

class JukeboxPauseTest {
    private final Queue<Runnable> mainThread = new ConcurrentLinkedQueue<>();
    private final MusicPlayer player = new MusicPlayer(new FakeOutput(), mainThread::add, PlayerSettings.DEFAULT.withRepeat(RepeatMode.ONE), () -> {});
    private final JukeboxPause jukebox = new JukeboxPause(player);

    @BeforeEach
    void play() throws URISyntaxException {
        Path file = Path.of(Objects.requireNonNull(getClass().getResource("/audio/tone.wav")).toURI());
        Track track = new Track("tone", file, "Tone", Path.of("cover.png"), 0, 0);
        player.setQueue(TrackSource.ALL, List.of(track));
        player.play(track);
        tickUntil(false, State.PLAYING);
    }

    @AfterEach
    void close() {
        player.close();
    }

    private void runTasks() {
        for (Runnable task = mainThread.poll(); task != null; task = mainThread.poll()) task.run();
    }

    private void tickUntil(boolean heard, State state) {
        Await.until("the player is " + state, () -> {
            runTasks();
            jukebox.tick(heard);
            return player.state() == state;
        });
    }

    @Test
    void pausesWhileARecordPlays() {
        tickUntil(true, State.PAUSED);
        tickUntil(false, State.PLAYING);
    }

    @Test
    void doesNotInsist() {
        tickUntil(true, State.PAUSED);
        player.togglePlay();
        tickUntil(true, State.PLAYING);
        for (int i = 0; i < 20; i++) jukebox.tick(true);
        tickUntil(true, State.PLAYING);
    }

    @Test
    void leavesThePauseOfTheUserAlone() {
        player.togglePlay();
        tickUntil(false, State.PAUSED);
        for (int i = 0; i < 5; i++) jukebox.tick(true);
        for (int i = 0; i < 5; i++) jukebox.tick(false);
        runTasks();
        assertEquals(State.PAUSED, player.state());
    }
}
