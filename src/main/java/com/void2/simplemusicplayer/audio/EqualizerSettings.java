package com.void2.simplemusicplayer.audio;

import com.void2.simplemusicplayer.Java17;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Position of every slider of the equalizer.
 *
 * @param preamp gain of the whole signal in dB
 * @param gains  gain of each of the {@link #BANDS} in dB
 */
public record EqualizerSettings(boolean enabled, float preamp, List<Float> gains) {
    /** Center frequencies in Hz. */
    public static final List<Integer> BANDS = List.of(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000);
    public static final float MAX_GAIN = 12f;
    public static final EqualizerSettings DEFAULT = new EqualizerSettings(false, 0f, EqualizerPreset.FLAT.gains());

    public EqualizerSettings {
        preamp = limit(preamp);
        List<Float> complete = new ArrayList<>(Collections.nCopies(BANDS.size(), 0f));
        for (int i = 0; i < Math.min(gains.size(), complete.size()); i++) complete.set(i, limit(gains.get(i)));
        gains = List.copyOf(complete);
    }

    private static float limit(float gain) {
        return Float.isFinite(gain) ? Java17.clamp(gain, -MAX_GAIN, MAX_GAIN) : 0f;
    }

    public EqualizerSettings withEnabled(boolean enabled) {
        return new EqualizerSettings(enabled, preamp, gains);
    }

    public EqualizerSettings withPreamp(float preamp) {
        return new EqualizerSettings(enabled, preamp, gains);
    }

    public EqualizerSettings withGain(int band, float gain) {
        List<Float> changed = new ArrayList<>(gains);
        changed.set(band, gain);
        return new EqualizerSettings(enabled, preamp, changed);
    }

    public EqualizerSettings withPreset(EqualizerPreset preset) {
        return new EqualizerSettings(true, 0f, preset.gains());
    }

    /** True if the sound passes through unchanged. */
    boolean isTransparent() {
        return !enabled || preamp == 0f && gains.stream().allMatch(gain -> gain == 0f);
    }
}
