package com.void2.simplemusicplayer.player;

import com.void2.simplemusicplayer.audio.AudioOutput;
import com.void2.simplemusicplayer.audio.EqualizerSettings;
import com.void2.simplemusicplayer.audio.PlaybackEngine;
import com.void2.simplemusicplayer.audio.PlaybackSnapshot;
import com.void2.simplemusicplayer.audio.PlaybackSnapshot.State;
import com.void2.simplemusicplayer.library.Track;
import com.void2.simplemusicplayer.library.TrackSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.SplittableRandom;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;

/**
 * Everything the user can do with music. Holds the queue and the settings and drives the {@link PlaybackEngine}.
 * Must be used from the main thread only.
 */
public final class MusicPlayer implements AutoCloseable {
    /** Why the current track is playing. */
    public enum Origin {
        /** Started by the user; continues with the queue. */
        QUEUE,
        /** Music that belongs to the main menu or to a place in the world; goes on until released. */
        BACKGROUND
    }

    /** Pressing "previous" later than this restarts the track instead of leaving it. */
    private static final double RESTART_THRESHOLD_SECONDS = 3;
    private static final long NO_SESSION = -1;
    private static final Logger LOGGER = LoggerFactory.getLogger(MusicPlayer.class);

    private final PlaybackEngine engine;
    private final PlayQueue queue = new PlayQueue(new SplittableRandom());
    /** Always shuffled, endless and independent of what the user listens to. */
    private final PlayQueue background = new PlayQueue(new SplittableRandom());
    private final Runnable onSettingsChanged;
    private final List<Consumer<Track>> trackListeners = new ArrayList<>();
    private final List<Consumer<Track>> backgroundListeners = new ArrayList<>();
    private final List<Runnable> stopListeners = new ArrayList<>();

    private PlayerSettings settings;
    private TrackSource queueSource = TrackSource.ALL;
    private float outputLevel = 1f;
    private long session = NO_SESSION;
    private Track current;
    private Origin origin = Origin.QUEUE;
    /** The background music is fading out and nothing should follow it. */
    private boolean backgroundLeaves;
    private float crossfadeSeconds;
    private ToDoubleFunction<Track> trackGains = track -> 1;
    private float trackGain = 1f;
    private Track failedTrack;
    private int failuresInRow;

    public MusicPlayer(AudioOutput output, Executor mainThread, PlayerSettings settings, Runnable onSettingsChanged) {
        this.settings = settings;
        this.onSettingsChanged = onSettingsChanged;
        this.engine = new PlaybackEngine(output, new PlaybackEngine.Listener() {
            @Override
            public void onEnding(long session) {
                mainThread.execute(() -> handleEnding(session));
            }

            @Override
            public void onFinished(long session) {
                mainThread.execute(() -> handleFinished(session));
            }

            @Override
            public void onFailed(long session, Exception cause) {
                mainThread.execute(() -> handleFailed(session, cause));
            }
        });
        queue.setShuffle(settings.shuffle());
        queue.setRepeat(settings.repeat());
        background.setShuffle(true);
        background.setRepeat(RepeatMode.ALL);
        engine.setSpeed(settings.speed());
        engine.setEqualizer(settings.equalizer());
        applyGain();
    }

    // ---- state ----

    public Optional<Track> current() {
        return Optional.ofNullable(current);
    }

    public Origin origin() {
        return origin;
    }

    public State state() {
        return engine.snapshot().state();
    }

    /** True while a track is loaded, even if paused. The vanilla soundtrack has to stay quiet then. */
    public boolean isActive() {
        return state() != State.IDLE;
    }

    public PlaybackSnapshot progress() {
        return engine.snapshot();
    }

    public PlayerSettings settings() {
        return settings;
    }

    /** Where the tracks of the queue come from. */
    public TrackSource queueSource() {
        return queueSource;
    }

    public List<PlayQueue.Entry> lineup() {
        return queue.lineup();
    }

    /** Place of the user's current track in the {@link #lineup}, -1 if something else or nothing plays. */
    public int lineupIndex() {
        return current != null && origin == Origin.QUEUE ? queue.currentIndex() : -1;
    }

    /** The track that will follow the current one, if that is known. */
    public Optional<Track> upcoming() {
        return origin == Origin.QUEUE ? queue.upcoming() : Optional.empty();
    }

    /** The track that could not be played, until something plays successfully or is started by the user. */
    public Optional<Track> failedTrack() {
        return Optional.ofNullable(failedTrack);
    }

    /** Called with every track the user's queue starts. */
    public void onTrackStarted(Consumer<Track> listener) {
        trackListeners.add(listener);
    }

    /** Called with every track of the background music. */
    public void onBackgroundStarted(Consumer<Track> listener) {
        backgroundListeners.add(listener);
    }

    /** Called when the user stops the music, not when a track or the queue ends. */
    public void onStopped(Runnable listener) {
        stopListeners.add(listener);
    }

    // ---- playback ----

    /** Plays {@code track} and then the rest of {@code tracks}, the contents of {@code from}. */
    public void play(Track track, TrackSource from, List<Track> tracks) {
        setQueue(from, tracks);
        play(track);
    }

    /** Plays a track of the current queue. */
    public void play(Track track) {
        play(track, 0);
    }

    /** @param startFraction where to begin, from 0 to 1 */
    public void play(Track track, double startFraction) {
        queue.select(track);
        startByUser(Origin.QUEUE, track, startFraction);
    }

    /** Jumps to a place in the {@link #lineup}. */
    public void play(PlayQueue.Entry entry) {
        if (queue.select(entry)) startByUser(Origin.QUEUE, entry.track(), 0);
    }

    /** Plays a track after the current one, or at once if the user listens to nothing. */
    public void playNext(Track track) {
        queue.addNext(track);
        startExtras();
    }

    /** Plays a track after the others that were put in line, or at once if the user listens to nothing. */
    public void playLater(Track track) {
        queue.addLast(track);
        startExtras();
    }

    public void removeFromLine(PlayQueue.Entry entry) {
        queue.remove(entry);
    }

    private void startExtras() {
        if (state() == State.IDLE || origin == Origin.BACKGROUND) startNext();
    }

    /** Replaces the queue without interrupting the current track. */
    public void setQueue(TrackSource from, List<Track> tracks) {
        if (from.equals(queueSource)) queue.updateTracks(tracks);
        else queue.setTracks(tracks);
        queueSource = from;
    }

    /** Takes over new titles and forgets deleted tracks. {@link #setQueue} does the same for the rest of the queue. */
    public void refreshTracks(Function<Track, Optional<Track>> newest) {
        if (current != null) current = newest.apply(current).orElse(current);
        queue.refreshExtras(newest);
    }

    /** Pauses, resumes, or starts the queue if nothing is loaded. */
    public void togglePlay() {
        switch (state()) {
            case PLAYING -> engine.pause(0);
            case PAUSED -> engine.resume(0);
            case IDLE -> {
                if (queue.hasExtras()) startNext();
                else queue.current().or(queue::next).ifPresent(track -> startByUser(Origin.QUEUE, track, 0));
            }
            case LOADING -> { }
        }
    }

    /** Gets quieter and pauses; for reasons other than a button. */
    public void pauseSoftly(float seconds) {
        engine.pause(seconds);
    }

    public void resumeSoftly(float seconds) {
        engine.resume(seconds);
    }

    public void next() {
        if (skipsBackground()) background.next().ifPresent(track -> startByUser(Origin.BACKGROUND, track, 0));
        else startNext();
    }

    private void startNext() {
        queue.next().ifPresent(track -> startByUser(Origin.QUEUE, track, 0));
    }

    public void previous() {
        if (current != null && engine.snapshot().currentPositionSeconds() > RESTART_THRESHOLD_SECONDS) {
            engine.seek(0);
        } else if (skipsBackground()) {
            background.previous().ifPresent(track -> startByUser(Origin.BACKGROUND, track, 0));
        } else {
            queue.previous().ifPresent(track -> startByUser(Origin.QUEUE, track, 0));
        }
    }

    /** With a single background track there is nothing to skip to, so the user means the own queue. */
    private boolean skipsBackground() {
        return isPlayingBackground() && !backgroundLeaves && background.size() > 1;
    }

    public void stop() {
        engine.stop();
        session = NO_SESSION;
        current = null;
        stopListeners.forEach(Runnable::run);
    }

    public void seekBy(double seconds) {
        engine.seek(Math.max(0, engine.snapshot().currentPositionSeconds() + seconds));
    }

    /** @param fraction position in the track from 0 to 1 */
    public void seek(double fraction) {
        engine.seek(fraction * engine.snapshot().durationSeconds());
    }

    // ---- background music ----

    /**
     * Plays {@code tracks} in random order without an end, starting with a fade. Whatever plays now fades out.
     *
     * @param tracks must not be empty
     */
    public void playBackground(List<Track> tracks, float fadeSeconds) {
        background.setTracks(tracks);
        background.next().ifPresent(track -> start(Origin.BACKGROUND, track, 0, fadeSeconds));
    }

    /** Changes what follows the current background track, which has to be among {@code tracks}. */
    public void updateBackground(List<Track> tracks) {
        background.updateTracks(tracks);
        if (isPlayingBackground()) engine.setLoop(loops());
    }

    public boolean isPlayingBackground() {
        return current != null && origin == Origin.BACKGROUND;
    }

    /** Cancels a fade to silence. */
    public void fadeBackgroundIn(float seconds) {
        if (!isPlayingBackground()) return;
        backgroundLeaves = false;
        engine.fadeIn(seconds);
    }

    public void fadeBackgroundOut(float seconds) {
        if (!isPlayingBackground()) return;
        backgroundLeaves = true;
        engine.fadeOut(seconds);
    }

    // ---- settings ----

    public void setVolume(float volume) {
        update(settings.withVolume(volume).withMuted(false));
    }

    public void toggleMute() {
        update(settings.withMuted(!settings.muted()));
    }

    public void toggleShuffle() {
        update(settings.withShuffle(!settings.shuffle()));
        queue.setShuffle(settings.shuffle());
    }

    public void cycleRepeat() {
        update(settings.withRepeat(settings.repeat().next()));
        queue.setRepeat(settings.repeat());
        if (origin == Origin.QUEUE) engine.setLoop(loops());
    }

    public void setSpeed(float speed) {
        update(settings.withSpeed(speed));
        engine.setSpeed(settings.speed());
    }

    public void setEqualizer(EqualizerSettings equalizer) {
        update(settings.withEqualizer(equalizer));
        engine.setEqualizer(equalizer);
    }

    /** @param level volume of the game itself, multiplied with the volume of the player */
    public void setOutputLevel(float level) {
        if (level == outputLevel) return;
        outputLevel = level;
        applyGain();
    }

    /** @param seconds how long a track fades into the next one, 0 to play them one after another */
    public void setCrossfade(float seconds) {
        if (seconds == crossfadeSeconds) return;
        crossfadeSeconds = seconds;
        engine.setCrossfade(seconds);
    }

    /** @param gains volume that makes each track as loud as the others; may change once more is known about a track */
    public void setTrackGains(ToDoubleFunction<Track> gains) {
        trackGains = gains;
    }

    /** Asks again for the volume of the current track. */
    public void updateTrackGain() {
        if (current == null) return;
        float gain = (float) trackGains.applyAsDouble(current);
        if (gain == trackGain) return;
        trackGain = gain;
        engine.setTrackGain(gain);
    }

    /** Continues on the audio device that is selected now. */
    public void reopenOutput() {
        engine.reopenOutput();
    }

    @Override
    public void close() {
        engine.close();
    }

    private void update(PlayerSettings changed) {
        settings = changed;
        applyGain();
        onSettingsChanged.run();
    }

    private void applyGain() {
        engine.setGain(settings.effectiveVolume() * outputLevel);
    }

    // ---- course of the music ----

    private PlayQueue activeQueue() {
        return origin == Origin.QUEUE ? queue : background;
    }

    private boolean loops() {
        return origin == Origin.QUEUE ? settings.repeat() == RepeatMode.ONE : background.size() == 1;
    }

    private void startByUser(Origin from, Track track, double startFraction) {
        failuresInRow = 0;
        failedTrack = null;
        start(from, track, startFraction, 0);
    }

    private void start(Origin from, Track track, double startFraction, float fadeSeconds) {
        origin = from;
        current = track;
        backgroundLeaves = false;
        trackGain = (float) trackGains.applyAsDouble(track);
        session = engine.play(track.file(), startFraction, loops(), fadeSeconds, trackGain);
        (from == Origin.QUEUE ? trackListeners : backgroundListeners).forEach(listener -> listener.accept(track));
    }

    /** Lets the next track fade in over the last seconds of this one. */
    private void handleEnding(long endingSession) {
        if (endingSession != session || backgroundLeaves) return;
        failuresInRow = 0;
        failedTrack = null;
        activeQueue().advance().ifPresent(track -> start(origin, track, 0, crossfadeSeconds));
    }

    private void handleFinished(long finishedSession) {
        if (finishedSession != session) return;
        failuresInRow = 0;
        failedTrack = null;
        continueWith(backgroundLeaves ? Optional.empty() : activeQueue().advance());
    }

    private void handleFailed(long failedSession, Exception cause) {
        if (failedSession != session) return;
        LOGGER.error("Unable to play {}", current.file(), cause);
        failedTrack = current;
        failuresInRow++;
        // Skip a damaged file, but give up once the whole queue turned out to be unplayable.
        boolean skip = !backgroundLeaves && failuresInRow < activeQueue().size();
        continueWith(skip ? activeQueue().next() : Optional.empty());
    }

    private void continueWith(Optional<Track> next) {
        next.ifPresentOrElse(track -> start(origin, track, 0, 0), () -> current = null);
    }
}
