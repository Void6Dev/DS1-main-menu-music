package com.void2.simplemusicplayer.audio;

import org.lwjgl.stb.STBVorbis;
import org.lwjgl.stb.STBVorbisInfo;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.io.EOFException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Path;

/** Ogg Vorbis through stb_vorbis. The compressed file stays in native memory until {@link #close()}. */
final class OggDecoder implements AudioDecoder {
    private final PcmFormat format;
    private final long totalFrames;
    private ByteBuffer data;
    private long handle;

    OggDecoder(Path file) throws IOException {
        data = readToNativeMemory(file);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer error = stack.mallocInt(1);
            handle = STBVorbis.stb_vorbis_open_memory(data, error, null);
            if (handle == MemoryUtil.NULL) {
                throw new IOException("Not a valid Ogg Vorbis file (stb_vorbis error " + error.get(0) + ")");
            }
            STBVorbisInfo info = STBVorbisInfo.malloc(stack);
            STBVorbis.stb_vorbis_get_info(handle, info);
            format = new PcmFormat(Math.min(info.channels(), 2), info.sample_rate());
            totalFrames = Integer.toUnsignedLong(STBVorbis.stb_vorbis_stream_length_in_samples(handle));
        } catch (IOException | RuntimeException e) {
            close();
            throw e;
        }
    }

    private static ByteBuffer readToNativeMemory(Path file) throws IOException {
        try (FileChannel channel = FileChannel.open(file)) {
            long size = channel.size();
            if (size == 0) throw new EOFException("File is empty");
            if (size > Integer.MAX_VALUE) throw new IOException("File is too large");

            ByteBuffer buffer = MemoryUtil.memAlloc((int) size);
            try {
                while (buffer.hasRemaining()) {
                    if (channel.read(buffer) < 0) throw new EOFException("File was truncated while reading");
                }
                return buffer.flip();
            } catch (IOException | RuntimeException e) {
                MemoryUtil.memFree(buffer);
                throw e;
            }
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
    public int read(ShortBuffer target) {
        int frames = STBVorbis.stb_vorbis_get_samples_short_interleaved(handle, format.channels(), target);
        target.position(target.position() + frames * format.channels());
        return frames;
    }

    @Override
    public void seek(long frame) throws IOException {
        boolean moved = frame <= 0
                ? STBVorbis.stb_vorbis_seek_start(handle)
                : STBVorbis.stb_vorbis_seek(handle, (int) Math.min(frame, totalFrames - 1));
        if (!moved) throw new IOException("Seek failed");
    }

    @Override
    public void close() {
        if (handle != MemoryUtil.NULL) {
            STBVorbis.stb_vorbis_close(handle);
            handle = MemoryUtil.NULL;
        }
        if (data != null) {
            MemoryUtil.memFree(data);
            data = null;
        }
    }
}
