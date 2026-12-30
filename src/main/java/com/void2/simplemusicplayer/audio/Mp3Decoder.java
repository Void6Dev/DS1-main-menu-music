package com.void2.simplemusicplayer.audio;

import com.void2.simplemusicplayer.Java17;

import javazoom.jl.decoder.Bitstream;
import javazoom.jl.decoder.BitstreamException;
import javazoom.jl.decoder.Decoder;
import javazoom.jl.decoder.Header;
import javazoom.jl.decoder.JavaLayerException;
import javazoom.jl.decoder.SampleBuffer;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.nio.ShortBuffer;
import java.nio.file.Files;
import java.nio.file.Path;

/** MP3 through JLayer. MP3 has no reliable length field, so the frames are counted once on open. */
final class Mp3Decoder implements AudioDecoder {
    /** Frames may borrow bits from earlier ones, so a seek decodes a few extra frames first. */
    private static final int PREROLL_FRAMES = 2;

    private final Path file;
    private final PcmFormat format;
    private final int samplesPerMp3Frame;
    private final long mp3Frames;

    private Bitstream bitstream;
    private Decoder decoder;
    private short[] pending = new short[0];
    private int pendingOffset;
    private int pendingLength;

    Mp3Decoder(Path file) throws IOException {
        this.file = file;
        reopen();
        try {
            Header first = nextHeader();
            if (first == null) throw new IOException("Not a valid MP3 file");
            format = new PcmFormat(first.mode() == Header.SINGLE_CHANNEL ? 1 : 2, first.frequency());
            samplesPerMp3Frame = samplesPerFrame(first);

            long count = 0;
            for (Header header = first; header != null; header = nextHeader()) {
                count++;
                bitstream.closeFrame();
            }
            mp3Frames = count;
            reopen();
        } catch (IOException | RuntimeException e) {
            close();
            throw e;
        }
    }

    private static int samplesPerFrame(Header header) {
        return switch (header.layer()) {
            case 1 -> 384;
            case 2 -> 1152;
            default -> header.version() == Header.MPEG1 ? 1152 : 576;
        };
    }

    private void reopen() throws IOException {
        close();
        bitstream = new Bitstream(new BufferedInputStream(Files.newInputStream(file), 1 << 16));
        decoder = new Decoder();
        pendingOffset = pendingLength = 0;
    }

    private Header nextHeader() throws IOException {
        try {
            return bitstream.readFrame();
        } catch (BitstreamException e) {
            throw new IOException("Damaged MP3 stream", e);
        }
    }

    @Override
    public PcmFormat format() {
        return format;
    }

    @Override
    public long totalFrames() {
        return mp3Frames * samplesPerMp3Frame;
    }

    @Override
    public int read(ShortBuffer target) throws IOException {
        int start = target.position();
        while (target.hasRemaining()) {
            if (pendingOffset == pendingLength && !decodeNext()) break;
            int count = Math.min(target.remaining(), pendingLength - pendingOffset);
            target.put(pending, pendingOffset, count);
            pendingOffset += count;
        }
        return (target.position() - start) / format.channels();
    }

    private boolean decodeNext() throws IOException {
        Header header = nextHeader();
        if (header == null) return false;
        try {
            SampleBuffer output = (SampleBuffer) decoder.decodeFrame(header, bitstream);
            pending = output.getBuffer();
            pendingOffset = 0;
            pendingLength = output.getBufferLength();
            return true;
        } catch (JavaLayerException | ArrayIndexOutOfBoundsException e) {
            // JLayer reports some kinds of damaged input as an array overrun.
            throw new IOException("Damaged MP3 frame", e);
        } finally {
            bitstream.closeFrame();
        }
    }

    @Override
    public void seek(long frame) throws IOException {
        long target = Java17.clampLong(frame, 0, totalFrames());
        long mp3Frame = target / samplesPerMp3Frame;
        long firstDecoded = Math.max(0, mp3Frame - PREROLL_FRAMES);

        reopen();
        for (long i = 0; i < firstDecoded; i++) {
            if (nextHeader() == null) return;
            bitstream.closeFrame();
        }
        for (long i = firstDecoded; i <= mp3Frame; i++) {
            if (!decodeNext()) return;
        }
        pendingOffset = Math.min(pendingLength, (int) (target % samplesPerMp3Frame) * format.channels());
    }

    @Override
    public void close() {
        if (bitstream == null) return;
        try {
            bitstream.close();
        } catch (BitstreamException ignored) {
            // The file was only read, nothing can be lost here.
        }
        bitstream = null;
    }
}
