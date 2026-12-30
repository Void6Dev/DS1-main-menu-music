package com.void2.simplemusicplayer.audio;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

/** Ready-made equalizer curves, one gain in dB per band. */
public enum EqualizerPreset {
    FLAT(0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
    BASS(7, 6, 5, 3, 1, 0, 0, 0, 0, 0),
    TREBLE(0, 0, 0, 0, 0, 1, 3, 5, 6, 7),
    VOCAL(-3, -3, -2, 1, 3, 4, 4, 2, 0, -1),
    ROCK(5, 4, 3, 1, -1, -1, 1, 3, 4, 5),
    POP(-1, 1, 3, 4, 3, 0, -1, -1, 1, 2),
    ELECTRONIC(6, 5, 2, 0, -2, 1, 0, 2, 4, 6),
    CLASSICAL(4, 3, 2, 1, -1, -1, 0, 2, 3, 4);

    private final List<Float> gains;

    EqualizerPreset(int... gains) {
        this.gains = IntStream.of(gains).mapToObj(gain -> (float) gain).toList();
    }

    public List<Float> gains() {
        return gains;
    }

    /** @return empty if the user has moved the sliders */
    public static Optional<EqualizerPreset> matching(EqualizerSettings settings) {
        return Arrays.stream(values()).filter(preset -> preset.gains.equals(settings.gains())).findFirst();
    }
}
