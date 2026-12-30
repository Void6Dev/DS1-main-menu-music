package com.void2.simplemusicplayer.audio;

import java.io.IOException;
import java.nio.ShortBuffer;

/** An audio device. Used only from the {@link PlaybackEngine} thread. */
public interface AudioOutput extends AutoCloseable {
    /** Opens the device if needed and prepares an empty queue for PCM of the given format. */
    Voice open(PcmFormat format) throws IOException;

    boolean isOpen();

    /** Closes the device with all its voices. */
    @Override
    void close();

    /** Queue of PCM buffers. All voices of a device are heard together. */
    interface Voice extends AutoCloseable {
        boolean hasFreeBuffer();

        /** Queues everything between the position and the limit of {@code pcm}. */
        void enqueue(ShortBuffer pcm) throws IOException;

        /** Starts or resumes playback; restarts it if the queue ran dry. Does nothing while already playing. */
        void play();

        void pause();

        /** Stops playback and drops the queue. */
        void flush();

        /** Recycles fully played buffers and returns how many there were. */
        int reclaim();

        /** Frames played since the start of the oldest buffer that is still queued. */
        long playedFrames();

        /** @param gain more than 1 makes the sound louder than it is in the file */
        void setGain(float gain);

        void setSpeed(float speed);

        @Override
        void close();
    }
}
