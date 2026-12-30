package com.void2.simplemusicplayer.audio;

import java.io.IOException;
import java.nio.ShortBuffer;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Device without a clock: while playing, a voice finishes one buffer per {@link Voice#reclaim()}. */
public final class FakeOutput implements AudioOutput {
    private static final int BUFFER_COUNT = 4;

    /** Voices that are not closed yet, the newest one last. */
    public final List<FakeVoice> voices = new CopyOnWriteArrayList<>();
    public volatile boolean open;
    public volatile boolean unavailable;
    /** Of the voice that was changed last. */
    public volatile float gain = 1f;
    public volatile float speed = 1f;
    public volatile long consumedFrames;
    public volatile int openings;
    public volatile int mostVoices;

    @Override
    public Voice open(PcmFormat format) throws IOException {
        if (unavailable) throw new IOException("No audio device available");
        if (!open) openings++;
        open = true;
        FakeVoice voice = new FakeVoice(format);
        voices.add(voice);
        mostVoices = Math.max(mostVoices, voices.size());
        return voice;
    }

    @Override
    public boolean isOpen() {
        return open;
    }

    @Override
    public void close() {
        voices.clear();
        open = false;
    }

    public final class FakeVoice implements Voice {
        private final Deque<Integer> queue = new ArrayDeque<>();
        private final PcmFormat format;
        private boolean playing;
        public volatile float gain = 1f;

        FakeVoice(PcmFormat format) {
            this.format = format;
        }

        @Override
        public boolean hasFreeBuffer() {
            return queue.size() < BUFFER_COUNT;
        }

        @Override
        public void enqueue(ShortBuffer pcm) {
            queue.add(pcm.remaining() / format.channels());
        }

        @Override
        public void play() {
            playing = true;
        }

        @Override
        public void pause() {
            playing = false;
        }

        @Override
        public void flush() {
            queue.clear();
            playing = false;
        }

        @Override
        public int reclaim() {
            if (!playing || queue.isEmpty()) return 0;
            consumedFrames += queue.remove();
            return 1;
        }

        @Override
        public long playedFrames() {
            return 0;
        }

        @Override
        public void setGain(float gain) {
            this.gain = gain;
            FakeOutput.this.gain = gain;
        }

        @Override
        public void setSpeed(float speed) {
            FakeOutput.this.speed = speed;
        }

        @Override
        public void close() {
            voices.remove(this);
        }
    }
}
