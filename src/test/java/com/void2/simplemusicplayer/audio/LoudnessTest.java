package com.void2.simplemusicplayer.audio;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

class LoudnessTest {
    /** The expected values were measured by the filter "ebur128" of ffmpeg. */
    @ParameterizedTest
    @CsvSource({"OGG, -21.7, -20.7", "MP3, -22.2, -21.5", "WAV, -21.6, -18.1"})
    void measuresLikeOthers(AudioFileType type, double lufs, double peak) throws IOException {
        Loudness loudness = Loudness.measure(DecoderTest.tone(type));
        assertEquals(lufs, loudness.lufs(), 0.15);
        assertEquals(peak, 20 * Math.log10(loudness.peak()), 0.15);
    }

    @Test
    void levelsWithoutDistortion() {
        assertEquals(0.5, new Loudness(-8, 1).gain(), 0.01, "loud music gets quieter");
        assertEquals(2, new Loudness(-20, 0.3).gain(), 0.01, "quiet music gets louder");
        assertEquals(1.25, new Loudness(-20, 0.8).gain(), 0.01, "but not above the highest level");
        assertEquals(1, new Loudness(-20, 1).gain(), 0.01);
        assertEquals(2.82, new Loudness(-50, 0.01).gain(), 0.01, "noise stays quiet");
        assertEquals(1, new Loudness(Double.NEGATIVE_INFINITY, 0).gain(), "silence");
    }
}
