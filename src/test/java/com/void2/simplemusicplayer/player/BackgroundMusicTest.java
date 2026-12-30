package com.void2.simplemusicplayer.player;

import com.void2.simplemusicplayer.Await;
import com.void2.simplemusicplayer.audio.FakeOutput;
import com.void2.simplemusicplayer.audio.PlaybackSnapshot.State;
import com.void2.simplemusicplayer.library.Track;
import com.void2.simplemusicplayer.library.TrackSource;
import com.void2.simplemusicplayer.player.BackgroundMusic.Program;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

class BackgroundMusicTest {
    private final FakeOutput output = new FakeOutput();
    private final BlockingQueue<Runnable> mainThread = new LinkedBlockingQueue<>();
    private final MusicPlayer player = new MusicPlayer(output, mainThread::add,
            PlayerSettings.DEFAULT, () -> { });
    private final BackgroundMusic music = new BackgroundMusic(player, 0.1f);
    private Track menuTrack;
    private Track userTrack;

    @BeforeEach
    void fillQueue() throws URISyntaxException {
        Path tone = Path.of(Objects.requireNonNull(getClass().getResource("/audio/tone.ogg")).toURI());
        menuTrack = new Track("menu", tone, "menu", Path.of("cover.png"), 0, 0);
        userTrack = new Track("user", tone, "user", Path.of("cover.png"), 0, 0);
        player.setQueue(TrackSource.ALL, List.of(userTrack));
    }

    @AfterEach
    void close() {
        player.close();
    }

    private static Program programOf(Track... tracks) {
        return tracks[0] == null ? null : new Program(tracks[0].key(), List.of(tracks), 0.1f);
    }

    private void tickUntil(Track wanted, String what, BooleanSupplier condition) {
        Await.until(what, () -> {
            for (Runnable task = mainThread.poll(); task != null; task = mainThread.poll()) task.run();
            music.tick(programOf(wanted));
            return condition.getAsBoolean();
        });
    }

    private void assertStaysSilent(Track wanted) throws InterruptedException {
        for (int i = 0; i < 20; i++) {
            music.tick(programOf(wanted));
            Thread.sleep(5);
        }
        assertEquals(State.IDLE, player.state());
    }

    @Test
    void playsInTheMenuAndFadesOutInTheWorld() {
        tickUntil(menuTrack, "it plays", () -> output.gain == 1f && player.isPlayingBackground());
        tickUntil(null, "it fades out", () -> player.state() == State.IDLE && !player.isPlayingBackground());
        assertEquals(0f, output.gain);
        tickUntil(menuTrack, "it is back on the next visit", () -> output.gain == 1f);
    }

    @Test
    void stopMeansSilenceUntilTheNextVisit() throws InterruptedException {
        tickUntil(menuTrack, "it plays", player::isPlayingBackground);
        player.stop();
        assertStaysSilent(menuTrack);
        music.tick(null);
        tickUntil(menuTrack, "it is back on the next visit", player::isPlayingBackground);
    }

    @Test
    void stoppingAnOwnTrackDoesNotStartMenuMusic() throws InterruptedException {
        player.play(userTrack);
        tickUntil(menuTrack, "the user's track plays", () -> player.state() == State.PLAYING);
        assertFalse(player.isPlayingBackground());
        player.stop();
        assertStaysSilent(menuTrack);
    }

    @Test
    void returnsAfterTheQueueHasEnded() {
        tickUntil(menuTrack, "it plays", player::isPlayingBackground);
        player.play(userTrack);
        assertFalse(player.isPlayingBackground());
        tickUntil(menuTrack, "it returns", player::isPlayingBackground);
    }

    @Test
    void doesNotRetryAnUnplayableTrack() throws InterruptedException {
        Track broken = new Track("broken", Path.of("missing.ogg"), "broken", Path.of("cover.png"), 0, 0);
        tickUntil(broken, "it fails", () -> player.failedTrack().isPresent());
        assertStaysSilent(broken);
    }

    @Test
    void goesOnIfTheNextProgramHasTheSameTrack() {
        tickUntil(menuTrack, "it plays", () -> output.gain == 1f);
        long session = player.progress().session();
        music.tick(programOf(userTrack, menuTrack));
        music.tick(null);
        music.tick(programOf(menuTrack, userTrack));
        assertEquals(session, player.progress().session());
        tickUntil(menuTrack, "the fade to silence is cancelled", () -> output.gain == 1f);
        assertEquals(session, player.progress().session());
    }

    @Test
    void anotherChoiceReplacesTheTrack() {
        tickUntil(menuTrack, "it plays", () -> player.state() == State.PLAYING);
        tickUntil(userTrack, "the other track plays", () -> player.current().filter(userTrack::equals).isPresent());
        assertTrue(player.isPlayingBackground());
    }
}
