package com.void2.simplemusicplayer.audio;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.nio.file.Path;

/** Measures how loud a track is over time, for drawing it. */
public final class WaveformReader {
    private static final int CHUNK_FRAMES = 4096;

    private WaveformReader() {}

    /** @return the loudest sample of each of {@code bars} equal parts of the track, scaled so that the maximum is 1 */
    public static float[] read(Path file, int bars) throws IOException {
        float[] peaks = new float[bars];
        try (AudioDecoder decoder = AudioFileType.openFile(file)) {
            int channels = decoder.format().channels();
            long total = Math.max(1, decoder.totalFrames());
            ShortBuffer chunk = ByteBuffer.allocateDirect(CHUNK_FRAMES * channels * Short.BYTES)
                    .order(ByteOrder.nativeOrder()).asShortBuffer();
            long position = 0;
            int frames;
            while ((frames = decoder.read(chunk.clear())) > 0) {
                if (Thread.currentThread().isInterrupted()) break;
                for (int i = 0; i < frames; i++) {
                    int bar = (int) Math.min(bars - 1, (position + i) * bars / total);
                    for (int channel = 0; channel < channels; channel++) {
                        peaks[bar] = Math.max(peaks[bar], Math.abs(chunk.get(i * channels + channel) / 32768f));
                    }
                }
                position += frames;
            }
        }
        float loudest = 0;
        for (float peak : peaks) loudest = Math.max(loudest, peak);
        if (loudest > 0) for (int i = 0; i < bars; i++) peaks[i] /= loudest;
        return peaks;
    }
}
