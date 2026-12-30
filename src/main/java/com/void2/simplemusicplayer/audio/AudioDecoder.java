package com.void2.simplemusicplayer.audio;

import java.io.IOException;
import java.nio.ShortBuffer;

/**
 * Pull-based decoder of one audio file. A frame is one sample for every channel.
 * Instances are not thread-safe and own every resource they open.
 */
public interface AudioDecoder extends AutoCloseable {
    PcmFormat format();

    long totalFrames();

    /**
     * Decodes into {@code target}, advancing its position.
     *
     * @return the number of frames written, 0 at the end of the track
     */
    int read(ShortBuffer target) throws IOException;

    void seek(long frame) throws IOException;

    @Override
    void close();

    default double durationSeconds() {
        return format().toSeconds(totalFrames());
    }
}
