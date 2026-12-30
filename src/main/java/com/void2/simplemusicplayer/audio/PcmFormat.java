package com.void2.simplemusicplayer.audio;

/** Layout of the 16-bit interleaved PCM that decoders produce and outputs consume. */
public record PcmFormat(int channels, int sampleRate) {
    public PcmFormat {
        if (channels < 1 || channels > 2) throw new IllegalArgumentException("Unsupported channel count: " + channels);
        if (sampleRate <= 0) throw new IllegalArgumentException("Invalid sample rate: " + sampleRate);
    }

    public double toSeconds(long frames) {
        return (double) frames / sampleRate;
    }

    public long toFrames(double seconds) {
        return (long) (seconds * sampleRate);
    }
}
