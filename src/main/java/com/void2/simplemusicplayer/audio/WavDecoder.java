package com.void2.simplemusicplayer.audio;

import com.void2.simplemusicplayer.Java17;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.UnsupportedAudioFileException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.nio.file.Path;

/** WAV of any bit depth, converted to 16-bit PCM by the JDK. */
final class WavDecoder implements AudioDecoder {
    private final Path file;
    private final PcmFormat format;
    private final long totalFrames;
    private AudioInputStream stream;

    WavDecoder(Path file) throws IOException {
        this.file = file;
        AudioInputStream source = openSource();
        try {
            AudioFormat sourceFormat = source.getFormat();
            format = new PcmFormat(Math.min(sourceFormat.getChannels(), 2), Math.round(sourceFormat.getSampleRate()));
            totalFrames = Math.max(0, source.getFrameLength());
            stream = convert(source);
        } catch (IOException | RuntimeException e) {
            source.close();
            throw e;
        }
    }

    private AudioInputStream openSource() throws IOException {
        try {
            return AudioSystem.getAudioInputStream(file.toFile());
        } catch (UnsupportedAudioFileException e) {
            throw new IOException("Not a valid WAV file", e);
        }
    }

    private AudioInputStream convert(AudioInputStream source) throws IOException {
        AudioFormat target = new AudioFormat(source.getFormat().getSampleRate(), 16, format.channels(), true, false);
        try {
            return AudioSystem.getAudioInputStream(target, source);
        } catch (IllegalArgumentException e) {
            throw new IOException("Unsupported WAV encoding: " + source.getFormat(), e);
        }
    }

    @Override
    public PcmFormat format() {
        return format;
    }

    @Override
    public long totalFrames() {
        return totalFrames;
    }

    @Override
    public int read(ShortBuffer target) throws IOException {
        int frameBytes = format.channels() * 2;
        byte[] bytes = stream.readNBytes(target.remaining() / format.channels() * frameBytes);
        int frames = bytes.length / frameBytes;
        target.put(ByteBuffer.wrap(bytes, 0, frames * frameBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer());
        return frames;
    }

    /** Skips in the raw file, before conversion, so that seeking does not decode everything up to the target. */
    @Override
    public void seek(long frame) throws IOException {
        AudioInputStream source = openSource();
        try {
            long remaining = Java17.clampLong(frame, 0, totalFrames) * source.getFormat().getFrameSize();
            while (remaining > 0) {
                long skipped = source.skip(remaining);
                if (skipped <= 0) break;
                remaining -= skipped;
            }
            AudioInputStream converted = convert(source);
            close();
            stream = converted;
        } catch (IOException | RuntimeException e) {
            source.close();
            throw e;
        }
    }

    @Override
    public void close() {
        try {
            stream.close();
        } catch (IOException ignored) {
            // The file was only read, nothing can be lost here.
        }
    }
}
