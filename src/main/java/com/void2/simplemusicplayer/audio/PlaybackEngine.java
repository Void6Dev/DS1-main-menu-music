package com.void2.simplemusicplayer.audio;

import com.void2.simplemusicplayer.Java17;
import com.void2.simplemusicplayer.audio.PlaybackSnapshot.State;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Plays one track at a time on a dedicated thread; while a new one fades in, the previous one may fade out below it.
 *
 * <p>All decoding and device access happens on that thread, so a slow frame or a world load can never starve the
 * audio. Public methods only post commands and may be called from any thread. Each {@link #play} opens a new session;
 * commands and events of older sessions are ignored.
 */
public final class PlaybackEngine implements AutoCloseable {
    /** Called on the engine thread. */
    public interface Listener {
        /**
         * The track will end in as many seconds as {@link #setCrossfade} says, so it is time to start the next one with
         * such a fade. If nothing starts, the track plays to its end. Not called for loops and very short tracks.
         */
        void onEnding(long session);

        void onFinished(long session);

        void onFailed(long session, Exception cause);
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(PlaybackEngine.class);
    private static final int BUFFER_FRAMES = 2048;
    private static final long PUMP_INTERVAL_MS = 20;
    private static final long KEEP_DEVICE_OPEN_MS = 5_000;
    /** How fast a new gain of a track is reached: two thirds of the way in this time. */
    private static final double GLIDE_SECONDS = 0.4;

    private final BlockingQueue<Runnable> commands = new LinkedBlockingQueue<>();
    private final ShortBuffer scratch = ByteBuffer.allocateDirect(BUFFER_FRAMES * 2 * Short.BYTES)
            .order(ByteOrder.nativeOrder()).asShortBuffer();
    private final AudioOutput output;
    private final Listener listener;
    private final Thread thread;

    /** Guards {@link #session} together with {@link #snapshot}. */
    private final Object stateLock = new Object();
    private long session;
    private volatile PlaybackSnapshot snapshot = PlaybackSnapshot.of(0, State.IDLE);
    private volatile float gain = 1f;
    private volatile float speed = 1f;
    private volatile float crossfadeSeconds;
    private volatile boolean closed;

    /** The fields below belong to the engine thread. */
    private ActiveTrack active;
    /** Tracks of older sessions that are fading out. */
    private final List<ActiveTrack> leaving = new ArrayList<>();
    private EqualizerSettings equalizerSettings = EqualizerSettings.DEFAULT;

    public PlaybackEngine(AudioOutput output, Listener listener) {
        this.output = output;
        this.listener = listener;
        this.thread = new Thread(this::run, "music-audio");
        this.thread.setDaemon(true);
        this.thread.start();
    }

    public PlaybackSnapshot snapshot() {
        return snapshot;
    }

    /**
     * @param startFraction where to begin, from 0 to 1
     * @param fadeSeconds   how long this track fades in while the one before it fades out; 0 replaces it at once
     * @param trackGain     see {@link #setTrackGain}
     * @return the session id that {@link Listener} events will carry
     */
    public long play(Path file, double startFraction, boolean loop, float fadeSeconds, float trackGain) {
        long id;
        synchronized (stateLock) {
            id = ++session;
            snapshot = PlaybackSnapshot.of(id, State.LOADING);
        }
        commands.add(() -> start(id, file, startFraction, loop, fadeSeconds, trackGain));
        return id;
    }

    public void stop() {
        synchronized (stateLock) {
            snapshot = PlaybackSnapshot.of(++session, State.IDLE);
        }
        commands.add(this::discardAll);
    }

    /** @param fadeSeconds how long to get quieter before the pause */
    public void pause(float fadeSeconds) {
        withActive(track -> track.pause(fadeSeconds));
    }

    /** @param fadeSeconds how long to get louder again; only used after a pause that has faded out */
    public void resume(float fadeSeconds) {
        withActive(track -> track.resume(fadeSeconds));
    }

    public void seek(double seconds) {
        withActive(track -> track.restartAt(track.decoder.format().toFrames(seconds)));
    }

    public void setLoop(boolean loop) {
        withActive(track -> track.loop = loop);
    }

    public void setGain(float gain) {
        this.gain = Java17.clamp(gain, 0f, 1f);
        withAll(ActiveTrack::applyGain);
    }

    /** Volume of the current track alone, to make all tracks equally loud; may be more than 1. Changes smoothly. */
    public void setTrackGain(float gain) {
        withActive(track -> track.trackGainTarget = gain);
    }

    /** Plays faster and higher or slower and lower. */
    public void setSpeed(float speed) {
        this.speed = speed;
        withAll(track -> track.voice.setSpeed(speed));
    }

    public void setEqualizer(EqualizerSettings settings) {
        commands.add(() -> equalizerSettings = settings);
        withAll(track -> track.equalizer.setSettings(settings));
    }

    /** @param seconds how long before the end of a track {@link Listener#onEnding} is called, 0 for never */
    public void setCrossfade(float seconds) {
        crossfadeSeconds = seconds;
    }

    /** Fades back to full volume, cancelling a running {@link #fadeOut}. */
    public void fadeIn(float seconds) {
        withActive(track -> track.fadeTo(1f, seconds));
    }

    /** Fades to silence and then finishes the session. A paused track finishes at once. */
    public void fadeOut(float seconds) {
        withActive(track -> {
            track.pausing = false;
            track.fadeTo(0f, track.paused ? 0f : seconds);
        });
    }

    /** Moves playback to a freshly opened device, for example after the player picked another one. */
    public void reopenOutput() {
        commands.add(() -> {
            long position = active == null ? 0 : active.positionFrames();
            leaving.forEach(ActiveTrack::close);
            leaving.clear();
            output.close();
            if (active != null) guarded(active, track -> {
                track.openVoice();
                track.restartAt(position);
            });
        });
    }

    @Override
    public void close() {
        closed = true;
        commands.add(this::discardAll);
        try {
            thread.join(2_000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void withActive(TrackAction action) {
        long target = snapshot.session();
        commands.add(() -> {
            if (active != null && active.session == target) guarded(active, action);
        });
    }

    /** Also reaches the tracks that are fading out. */
    private void withAll(TrackAction action) {
        withActive(action);
        commands.add(() -> leaving.removeIf(track -> !succeeds(track, action)));
    }

    // ---- engine thread ----

    private void run() {
        while (!closed) {
            try {
                Runnable command = nextCommand();
                if (command != null) command.run();
                if (active != null) guarded(active, ActiveTrack::pump);
                leaving.removeIf(track -> !succeeds(track, ActiveTrack::pump) || track.isOver());
            } catch (InterruptedException e) {
                break;
            } catch (RuntimeException e) {
                LOGGER.error("Audio thread error", e);
            }
        }
        discardAll();
        output.close();
    }

    private Runnable nextCommand() throws InterruptedException {
        if (active != null && !active.paused || !leaving.isEmpty()) return commands.poll(PUMP_INTERVAL_MS, TimeUnit.MILLISECONDS);
        if (active != null || !output.isOpen()) return commands.take();

        Runnable command = commands.poll(KEEP_DEVICE_OPEN_MS, TimeUnit.MILLISECONDS);
        if (command == null) output.close();
        return command;
    }

    private void start(long id, Path file, double startFraction, boolean loop, float fadeSeconds, float trackGain) {
        if (id != snapshot.session()) return; // Already replaced by a newer request.
        if (fadeSeconds > 0 && active != null && !active.paused) {
            active.pausing = false;
            active.fadeTo(0f, fadeSeconds);
            leaving.add(active);
            active = null;
        } else {
            discardAll();
        }

        AudioDecoder decoder = null;
        try {
            decoder = AudioFileType.openFile(file);
            ActiveTrack track = new ActiveTrack(id, decoder, loop, fadeSeconds, trackGain);
            track.openVoice();
            active = track;
            if (startFraction > 0) active.restartAt((long) (startFraction * decoder.totalFrames()));
        } catch (IOException | RuntimeException | LinkageError e) {
            if (active != null) discardActive();
            else if (decoder != null) decoder.close();
            fail(id, e instanceof Exception exception ? exception : new IOException(e));
        }
    }

    private void guarded(ActiveTrack track, TrackAction action) {
        try {
            action.run(track);
        } catch (IOException | RuntimeException e) {
            discardActive();
            fail(track.session, e);
        }
    }

    /** For a track that is fading out: nobody has to know if it breaks. */
    private static boolean succeeds(ActiveTrack track, TrackAction action) {
        try {
            action.run(track);
            return true;
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Unable to fade a track out: {}", e.toString());
            track.close();
            return false;
        }
    }

    private void discardActive() {
        if (active == null) return;
        active.close();
        active = null;
    }

    private void discardAll() {
        discardActive();
        leaving.forEach(ActiveTrack::close);
        leaving.clear();
    }

    private void finish(ActiveTrack track) {
        track.close();
        if (track != active) return;
        active = null;
        if (publish(track.session, PlaybackSnapshot.of(track.session, State.IDLE))) listener.onFinished(track.session);
    }

    private void fail(long id, Exception cause) {
        if (publish(id, PlaybackSnapshot.of(id, State.IDLE))) listener.onFailed(id, cause);
    }

    /** Does nothing for older sessions. */
    private boolean publish(long id, PlaybackSnapshot next) {
        synchronized (stateLock) {
            if (id != session) return false;
            snapshot = next;
            return true;
        }
    }

    @FunctionalInterface
    private interface TrackAction {
        void run(ActiveTrack track) throws IOException;
    }

    private record Chunk(long startFrame, int frames) {}

    /** Playback state of one session. */
    private final class ActiveTrack {
        final long session;
        final AudioDecoder decoder;
        final Equalizer equalizer = new Equalizer();
        final Deque<Chunk> queued = new ArrayDeque<>();
        AudioOutput.Voice voice;
        boolean loop;
        boolean paused;
        /** Getting quieter before a pause, or paused that way. */
        boolean pausing;
        boolean started;
        float trackGainTarget;

        private float trackGain;
        private long nextFrame;
        private boolean decoderDrained;
        private boolean endingReported;
        private float fadeLevel;
        private float fadeTarget = 1f;
        private float fadePerSecond;
        private long lastPumpNanos = System.nanoTime();
        private boolean over;

        ActiveTrack(long session, AudioDecoder decoder, boolean loop, float fadeInSeconds, float trackGain) {
            this.session = session;
            this.decoder = decoder;
            this.loop = loop;
            this.trackGain = trackGain;
            this.trackGainTarget = trackGain;
            this.fadeLevel = fadeInSeconds > 0 ? 0f : 1f;
            equalizer.setFormat(decoder.format());
            equalizer.setSettings(equalizerSettings);
            fadeTo(1f, fadeInSeconds);
        }

        void openVoice() throws IOException {
            voice = output.open(decoder.format());
            voice.setSpeed(speed);
            applyGain();
        }

        void close() {
            over = true;
            decoder.close();
            if (voice != null) voice.close();
        }

        boolean isOver() {
            return over;
        }

        void pump() throws IOException {
            advanceGain();
            if (fadeTarget == 0f && fadeLevel == 0f) {
                if (!pausing) {
                    finish(this);
                    return;
                }
                if (!paused) pauseNow();
            }
            for (int done = voice.reclaim(); done > 0; done--) queued.poll();
            boolean refilled = fill();
            if (queued.isEmpty()) {
                finish(this);
                return;
            }
            // Playing after every refill revives a source that ran dry. Without a refill it must not be touched:
            // a source that has just finished its last buffer would play that buffer again.
            if (!paused && (refilled || !started)) {
                voice.play();
                started = true;
            }

            double position = decoder.format().toSeconds(positionFrames());
            boolean current = publish(session, new PlaybackSnapshot(session, paused || pausing ? State.PAUSED : State.PLAYING,
                    position, decoder.durationSeconds(), speed, System.nanoTime()));
            if (current) reportEnding(position);
        }

        private void reportEnding(double position) {
            float crossfade = crossfadeSeconds;
            double duration = decoder.durationSeconds();
            if (endingReported || crossfade <= 0 || loop || paused || pausing || duration < 3 * crossfade) return;
            if ((duration - position) / speed > crossfade) return;
            endingReported = true;
            listener.onEnding(session);
        }

        private boolean fill() throws IOException {
            boolean refilled = false;
            while (!decoderDrained && voice.hasFreeBuffer()) {
                int frames = decode();
                if (frames == 0 && loop && nextFrame > 0) {
                    decoder.seek(0);
                    nextFrame = 0;
                    frames = decode();
                }
                if (frames == 0) {
                    decoderDrained = true;
                    break;
                }
                voice.enqueue(scratch.flip());
                queued.add(new Chunk(nextFrame, frames));
                nextFrame += frames;
                refilled = true;
            }
            return refilled;
        }

        private int decode() throws IOException {
            scratch.clear().limit(BUFFER_FRAMES * decoder.format().channels());
            int frames = decoder.read(scratch);
            equalizer.process(scratch);
            return frames;
        }

        void restartAt(long frame) throws IOException {
            long target = Java17.clampLong(frame, 0, Math.max(0, decoder.totalFrames() - 1));
            decoder.seek(target);
            voice.flush();
            queued.clear();
            nextFrame = target;
            decoderDrained = false;
            started = false;
            endingReported = false;
        }

        long positionFrames() {
            if (queued.isEmpty()) return nextFrame;
            long offset = voice.playedFrames();
            for (Chunk chunk : queued) {
                if (offset < chunk.frames) return chunk.startFrame + offset;
                offset -= chunk.frames;
            }
            return nextFrame;
        }

        void pause(float fadeSeconds) {
            // What was fading out would come back in the middle of the pause otherwise.
            leaving.forEach(ActiveTrack::close);
            leaving.clear();
            if (paused) return;
            if (fadeSeconds > 0) {
                pausing = true;
                fadeTo(0f, fadeSeconds);
            } else {
                pauseNow();
            }
        }

        private void pauseNow() {
            paused = true;
            voice.pause();
        }

        void resume(float fadeSeconds) {
            if (paused) started = false;
            paused = false;
            if (pausing) fadeTo(1f, fadeSeconds);
            pausing = false;
        }

        void fadeTo(float target, float seconds) {
            fadeTarget = target;
            fadePerSecond = seconds > 0 ? 1f / seconds : Float.POSITIVE_INFINITY;
        }

        private void advanceGain() {
            long now = System.nanoTime();
            float elapsed = (now - lastPumpNanos) * 1e-9f;
            lastPumpNanos = now;
            if (fadeLevel == fadeTarget && trackGain == trackGainTarget) return;

            float step = fadePerSecond == Float.POSITIVE_INFINITY ? 1f : fadePerSecond * elapsed;
            fadeLevel = fadeLevel < fadeTarget ? Math.min(fadeTarget, fadeLevel + step) : Math.max(fadeTarget, fadeLevel - step);
            trackGain += (trackGainTarget - trackGain) * (float) (1 - Math.exp(-elapsed / GLIDE_SECONDS));
            if (Math.abs(trackGainTarget - trackGain) < 0.002f) trackGain = trackGainTarget;
            applyGain();
        }

        /** Two tracks that fade into each other along a sine are together as loud as one. */
        void applyGain() {
            voice.setGain(gain * trackGain * (float) Math.sin(fadeLevel * Math.PI / 2));
        }
    }
}
