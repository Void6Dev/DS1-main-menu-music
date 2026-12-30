package com.void2.simplemusicplayer.audio;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.ShortBuffer;

import static org.junit.jupiter.api.Assertions.*;

class EqualizerTest {
    private static final PcmFormat STEREO = new PcmFormat(2, 44100);

    /** Loudness of a sine after the equalizer, compared with the original, in dB. */
    private static double gainAt(double frequency, EqualizerSettings settings, double amplitude) {
        Equalizer equalizer = new Equalizer();
        equalizer.setFormat(STEREO);
        equalizer.setSettings(settings);
        int frames = STEREO.sampleRate();
        ShortBuffer pcm = ShortBuffer.allocate(frames * 2);
        for (int i = 0; i < frames; i++) {
            short sample = (short) (Math.sin(2 * Math.PI * frequency * i / STEREO.sampleRate()) * amplitude * Short.MAX_VALUE);
            pcm.put(sample).put(sample);
        }
        double before = loudness(pcm);
        equalizer.process(pcm);
        return 20 * Math.log10(loudness(pcm) / before);
    }

    /** Skips the first half, where the filters are still settling. */
    private static double loudness(ShortBuffer pcm) {
        double sum = 0;
        for (int i = pcm.limit() / 2; i < pcm.limit(); i++) sum += (double) pcm.get(i) * pcm.get(i);
        return Math.sqrt(sum);
    }

    @Test
    void changesOnlyTheChosenBand() {
        int band = EqualizerSettings.BANDS.indexOf(1000);
        EqualizerSettings louder = EqualizerSettings.DEFAULT.withEnabled(true).withGain(band, 6f);
        assertEquals(6, gainAt(1000, louder, 0.1), 0.3);
        assertEquals(0, gainAt(60, louder, 0.1), 0.3);
        assertEquals(0, gainAt(12000, louder, 0.1), 0.3);
        assertEquals(-9, gainAt(1000, louder.withGain(band, -9f), 0.1), 0.3);
    }

    @Test
    void preampChangesEverything() {
        EqualizerSettings quieter = EqualizerSettings.DEFAULT.withEnabled(true).withPreamp(-6f);
        assertEquals(-6, gainAt(100, quieter, 0.1), 0.2);
        assertEquals(-6, gainAt(10000, quieter, 0.1), 0.2);
    }

    @Test
    void disabledMeansUntouched() {
        assertEquals(0, gainAt(1000, EqualizerSettings.DEFAULT.withPreset(EqualizerPreset.ROCK).withEnabled(false), 0.5), 0);
        assertEquals(0, gainAt(1000, EqualizerSettings.DEFAULT.withEnabled(true), 0.5), 0);
    }

    @Test
    void loudMusicDoesNotOverflow() {
        EqualizerSettings maximum = EqualizerSettings.DEFAULT.withEnabled(true).withPreamp(12f).withGain(5, 12f);
        Equalizer equalizer = new Equalizer();
        equalizer.setFormat(STEREO);
        equalizer.setSettings(maximum);
        ShortBuffer pcm = ShortBuffer.allocate(20000);
        for (int i = 0; i < 10000; i++) {
            short sample = (short) (Math.sin(2 * Math.PI * 1000 * i / 44100.0) * 32000);
            pcm.put(sample).put(sample);
        }
        equalizer.process(pcm);
        // An overflow would flip the sign between two neighbours of a slow wave.
        for (int i = 2; i < pcm.limit(); i++) assertTrue(Math.abs(pcm.get(i) - pcm.get(i - 2)) < 40000, "sample " + i);
    }

    @Test
    void recognizesPresets() {
        assertEquals(EqualizerPreset.BASS, EqualizerPreset.matching(EqualizerSettings.DEFAULT.withPreset(EqualizerPreset.BASS)).orElseThrow());
        assertTrue(EqualizerPreset.matching(EqualizerSettings.DEFAULT.withGain(0, 1f)).isEmpty());
    }

    @Test
    void waveformFollowsTheLoudness() throws IOException {
        for (AudioFileType type : AudioFileType.values()) {
            float[] bars = WaveformReader.read(DecoderTest.tone(type), 16);
            assertEquals(16, bars.length);
            for (int i = 1; i < 15; i++) assertTrue(bars[i] > 0.8f && bars[i] <= 1f, type + " " + i + ": " + bars[i]);
        }
    }
}
