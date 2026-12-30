package com.void2.simplemusicplayer.audio;

import com.void2.simplemusicplayer.Java17;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * How loud a whole track is to the ear, measured like radio stations and streaming services do (ITU-R BS.1770).
 *
 * @param lufs loudness, about -8 for modern pop and -20 for quiet music; negative infinity for silence
 * @param peak the loudest sample from 0 to 1
 */
public record Loudness(double lufs, double peak) {
    /** The same as for downloaded tracks. */
    private static final double TARGET_LUFS = -14;
    /** Very quiet recordings would turn into noise. */
    private static final double MAX_GAIN = decibels(9);
    /** For a track that is not measured yet; most music is louder than the target by about as much. */
    public static final double UNKNOWN_GAIN = decibels(-4);

    private static final int CHUNK_FRAMES = 4096;
    /** Loudness is measured in blocks of 400 ms, a new one every 100 ms. */
    private static final int STEPS_PER_SECOND = 10;
    private static final int STEPS_PER_BLOCK = 4;
    private static final double SILENCE_LUFS = -70;
    /** Blocks that are this much quieter than the rest do not count, or a long intro would make a track "quiet". */
    private static final double GATE_LU = -10;

    /** What to multiply the volume with, so that the track is as loud as the others and never distorted. */
    public double gain() {
        if (lufs == Double.NEGATIVE_INFINITY || peak <= 0) return 1;
        return Math.min(Math.min(decibels(TARGET_LUFS - lufs), MAX_GAIN), Math.max(1, 1 / peak));
    }

    private static double decibels(double gain) {
        return Math.pow(10, gain / 20);
    }

    /** Decodes the whole file, which takes a moment. */
    public static Loudness measure(Path file) throws IOException {
        try (AudioDecoder decoder = AudioFileType.openFile(file)) {
            int channels = decoder.format().channels();
            Meter meter = new Meter(channels, decoder.format().sampleRate());
            ShortBuffer chunk = ByteBuffer.allocateDirect(CHUNK_FRAMES * channels * Short.BYTES)
                    .order(ByteOrder.nativeOrder()).asShortBuffer();
            int frames;
            while ((frames = decoder.read(chunk.clear())) > 0) {
                if (Thread.currentThread().isInterrupted()) throw new IOException("Interrupted");
                for (int frame = 0; frame < frames; frame++) {
                    for (int channel = 0; channel < channels; channel++) meter.add(chunk.get(frame * channels + channel) / 32768.0, channel);
                    meter.endFrame();
                }
            }
            return meter.result();
        }
    }

    private static final class Meter {
        private final int framesPerStep;
        private final Filter[] shelves;
        private final Filter[] highPasses;
        /** Mean energy of every step of 100 ms. */
        private final List<Double> steps = new ArrayList<>();
        private double energy;
        private int frames;
        private double peak;

        Meter(int channels, int sampleRate) {
            framesPerStep = Math.max(1, sampleRate / STEPS_PER_SECOND);
            shelves = new Filter[channels];
            highPasses = new Filter[channels];
            for (int channel = 0; channel < channels; channel++) {
                shelves[channel] = Filter.shelf(sampleRate);
                highPasses[channel] = Filter.highPass(sampleRate);
            }
        }

        void add(double sample, int channel) {
            peak = Math.max(peak, Math.abs(sample));
            double heard = highPasses[channel].apply(shelves[channel].apply(sample));
            energy += heard * heard;
        }

        void endFrame() {
            if (++frames < framesPerStep) return;
            steps.add(energy / frames);
            energy = 0;
            frames = 0;
        }

        Loudness result() {
            // A sound shorter than one block is measured as a whole.
            if (steps.size() < STEPS_PER_BLOCK && frames > 0) endStep();
            List<Double> blocks = new ArrayList<>();
            int length = Java17.clamp(steps.size(), 1, STEPS_PER_BLOCK);
            for (int start = 0; start + length <= steps.size(); start++) {
                blocks.add(steps.subList(start, start + length).stream().mapToDouble(Double::doubleValue).average().orElse(0));
            }
            double audible = average(blocks, SILENCE_LUFS);
            return new Loudness(lufs(average(blocks, Math.max(SILENCE_LUFS, lufs(audible) + GATE_LU))), peak);
        }

        private void endStep() {
            steps.add(energy / frames);
        }

        private static double average(List<Double> blocks, double thresholdLufs) {
            return blocks.stream().mapToDouble(Double::doubleValue).filter(block -> lufs(block) > thresholdLufs).average().orElse(0);
        }

        private static double lufs(double energy) {
            return energy <= 0 ? Double.NEGATIVE_INFINITY : -0.691 + 10 * Math.log10(energy);
        }
    }

    /** The two filters of the standard, for any sample rate: they imitate the head and the ear. */
    private static final class Filter {
        private final double b0;
        private final double b1;
        private final double b2;
        private final double a1;
        private final double a2;
        private double memory1;
        private double memory2;

        private Filter(double b0, double b1, double b2, double a1, double a2) {
            this.b0 = b0;
            this.b1 = b1;
            this.b2 = b2;
            this.a1 = a1;
            this.a2 = a2;
        }

        static Filter shelf(int sampleRate) {
            double k = Math.tan(Math.PI * 1681.974450955533 / sampleRate);
            double q = 0.7071752369554196;
            double high = Math.pow(10, 3.999843853973347 / 20);
            double middle = Math.pow(high, 0.4996667741545416);
            double a0 = 1 + k / q + k * k;
            return new Filter((high + middle * k / q + k * k) / a0, 2 * (k * k - high) / a0, (high - middle * k / q + k * k) / a0,
                    2 * (k * k - 1) / a0, (1 - k / q + k * k) / a0);
        }

        static Filter highPass(int sampleRate) {
            double k = Math.tan(Math.PI * 38.13547087602444 / sampleRate);
            double q = 0.5003270373238773;
            double a0 = 1 + k / q + k * k;
            return new Filter(1, -2, 1, 2 * (k * k - 1) / a0, (1 - k / q + k * k) / a0);
        }

        double apply(double input) {
            double output = b0 * input + memory1;
            memory1 = b1 * input - a1 * output + memory2;
            memory2 = b2 * input - a2 * output;
            return output;
        }
    }
}
