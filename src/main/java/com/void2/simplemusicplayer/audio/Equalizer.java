package com.void2.simplemusicplayer.audio;

import java.nio.ShortBuffer;

/**
 * Graphic equalizer: one peaking filter per band (Audio EQ Cookbook by R. Bristow-Johnson) and a limiter, so that
 * raised bands get quieter for a moment instead of crackling. Not thread-safe.
 */
final class Equalizer {
    /** Bands are one octave apart. */
    private static final double Q = 1.41;
    private static final double CEILING = 0.98 * Short.MAX_VALUE;
    private static final double LIMITER_RELEASE_SECONDS = 0.2;

    private EqualizerSettings settings = EqualizerSettings.DEFAULT;
    private PcmFormat format;
    private Filter[] filters = {};
    private double preamp = 1;
    private double limiterGain = 1;
    private double limiterRelease;

    void setSettings(EqualizerSettings settings) {
        this.settings = settings;
        rebuild();
    }

    /** Has to be called before the first {@link #process} of a track. */
    void setFormat(PcmFormat format) {
        this.format = format;
        filters = new Filter[0];
        limiterGain = 1;
        limiterRelease = 1 / (LIMITER_RELEASE_SECONDS * format.sampleRate());
        rebuild();
    }

    /** Filters everything between the start and the position of {@code pcm} in place. */
    void process(ShortBuffer pcm) {
        if (settings.isTransparent()) return;
        int channels = format.channels();
        double[] frame = new double[channels];
        for (int start = 0; start + channels <= pcm.position(); start += channels) {
            double peak = 0;
            for (int channel = 0; channel < channels; channel++) {
                double sample = pcm.get(start + channel) * preamp;
                for (Filter filter : filters) sample = filter.apply(sample, channel);
                frame[channel] = sample;
                peak = Math.max(peak, Math.abs(sample));
            }
            limiterGain = Math.min(peak > CEILING ? CEILING / peak : 1, limiterGain + limiterRelease);
            for (int channel = 0; channel < channels; channel++) {
                pcm.put(start + channel, (short) Math.round(frame[channel] * limiterGain));
            }
        }
    }

    private void rebuild() {
        if (format == null) return;
        preamp = decibels(settings.preamp());
        // Bands near or above half of the sample rate cannot be filtered.
        int usable = (int) EqualizerSettings.BANDS.stream().filter(band -> band < 0.45 * format.sampleRate()).count();
        if (filters.length != usable) {
            filters = new Filter[usable];
            for (int i = 0; i < usable; i++) filters[i] = new Filter(format.channels());
        }
        // Existing filters keep their memory, otherwise every movement of a slider would click.
        for (int i = 0; i < usable; i++) {
            filters[i].tune(EqualizerSettings.BANDS.get(i), settings.gains().get(i), format.sampleRate());
        }
    }

    private static double decibels(double gain) {
        return Math.pow(10, gain / 20);
    }

    private static final class Filter {
        private final double[] memory1;
        private final double[] memory2;
        private double b0;
        private double b1;
        private double b2;
        private double a2;

        Filter(int channels) {
            memory1 = new double[channels];
            memory2 = new double[channels];
        }

        void tune(double frequency, double gain, double sampleRate) {
            double amplitude = Math.pow(10, gain / 40);
            double omega = 2 * Math.PI * frequency / sampleRate;
            double alpha = Math.sin(omega) / (2 * Q);
            double a0 = 1 + alpha / amplitude;
            b0 = (1 + alpha * amplitude) / a0;
            b1 = -2 * Math.cos(omega) / a0; // The same as a1 in a peaking filter.
            b2 = (1 - alpha * amplitude) / a0;
            a2 = (1 - alpha / amplitude) / a0;
        }

        double apply(double input, int channel) {
            double output = b0 * input + memory1[channel];
            memory1[channel] = b1 * (input - output) + memory2[channel];
            memory2[channel] = b2 * input - a2 * output;
            return output;
        }
    }
}
