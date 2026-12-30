package com.void2.simplemusicplayer.audio;

import org.lwjgl.openal.AL;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;
import org.lwjgl.openal.ALC;
import org.lwjgl.openal.ALC10;
import org.lwjgl.openal.ALCCapabilities;
import org.lwjgl.openal.EXTThreadLocalContext;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.Supplier;

/**
 * OpenAL output with its own device and thread-local context.
 *
 * <p>Sharing Minecraft's context would be simpler, but the game destroys it on every sound reload (F3+T, device
 * change) and source ids from the old context may then point at the game's own sounds.
 */
public final class OpenAlOutput implements AudioOutput {
    private static final int BUFFER_COUNT = 10;
    /** OpenAL would not go above 1 by itself. */
    private static final float MAX_GAIN = 4f;

    private final Supplier<String> preferredDevice;
    private final List<Source> sources = new ArrayList<>();
    private long device = MemoryUtil.NULL;
    private long context = MemoryUtil.NULL;

    /** @param preferredDevice OpenAL device name; blank or unavailable means the system default */
    public OpenAlOutput(Supplier<String> preferredDevice) {
        this.preferredDevice = preferredDevice;
    }

    @Override
    public Voice open(PcmFormat format) throws IOException {
        if (!isOpen()) openContext();
        Source source = new Source(format);
        sources.add(source);
        try {
            source.prepare();
            return source;
        } catch (IOException e) {
            source.close();
            throw e;
        }
    }

    private void openContext() throws IOException {
        try {
            device = openDevice();
            ALCCapabilities capabilities = ALC.createCapabilities(device);
            if (!capabilities.ALC_EXT_thread_local_context) {
                throw new IOException("OpenAL driver has no thread-local contexts");
            }
            context = ALC10.alcCreateContext(device, (IntBuffer) null);
            if (context == MemoryUtil.NULL || !EXTThreadLocalContext.alcSetThreadContext(context)) {
                throw new IOException("Unable to create an OpenAL context");
            }
            AL.createCapabilities(capabilities);
        } catch (IOException | RuntimeException e) {
            close();
            throw e;
        }
    }

    private long openDevice() throws IOException {
        String name = preferredDevice.get();
        long opened = MemoryUtil.NULL;
        if (name != null && !name.isBlank()) opened = ALC10.alcOpenDevice(name);
        if (opened == MemoryUtil.NULL) opened = ALC10.alcOpenDevice((CharSequence) null);
        if (opened == MemoryUtil.NULL) throw new IOException("No audio device available");
        return opened;
    }

    private static void checkError(String action) throws IOException {
        int error = AL10.alGetError();
        if (error != AL10.AL_NO_ERROR) throw new IOException("OpenAL failed to " + action + ": " + AL10.alGetString(error));
    }

    @Override
    public boolean isOpen() {
        return context != MemoryUtil.NULL;
    }

    @Override
    public void close() {
        for (Source source : List.copyOf(sources)) source.close();
        if (context != MemoryUtil.NULL) {
            EXTThreadLocalContext.alcSetThreadContext(MemoryUtil.NULL);
            AL.setCurrentThread(null);
            ALC10.alcDestroyContext(context);
            context = MemoryUtil.NULL;
        }
        if (device != MemoryUtil.NULL) {
            ALC10.alcCloseDevice(device);
            device = MemoryUtil.NULL;
        }
    }

    private final class Source implements Voice {
        private final PcmFormat format;
        private final Deque<Integer> freeBuffers = new ArrayDeque<>();
        private final int[] buffers = new int[BUFFER_COUNT];
        private int source;

        Source(PcmFormat format) {
            this.format = format;
        }

        void prepare() throws IOException {
            source = AL10.alGenSources();
            AL10.alGenBuffers(buffers);
            AL10.alSourcei(source, AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE);
            AL10.alSourcef(source, AL10.AL_MAX_GAIN, MAX_GAIN);
            checkError("create a source");
            for (int buffer : buffers) freeBuffers.add(buffer);
        }

        @Override
        public boolean hasFreeBuffer() {
            return !freeBuffers.isEmpty();
        }

        @Override
        public void enqueue(ShortBuffer pcm) throws IOException {
            int buffer = freeBuffers.remove();
            int alFormat = format.channels() == 1 ? AL10.AL_FORMAT_MONO16 : AL10.AL_FORMAT_STEREO16;
            AL10.alBufferData(buffer, alFormat, pcm, format.sampleRate());
            AL10.alSourceQueueBuffers(source, buffer);
            checkError("queue audio");
        }

        @Override
        public void play() {
            if (AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE) != AL10.AL_PLAYING) AL10.alSourcePlay(source);
        }

        @Override
        public void pause() {
            AL10.alSourcePause(source);
        }

        @Override
        public void flush() {
            // Rewind instead of stop: a stopped source reports every newly queued buffer as already played.
            AL10.alSourceRewind(source);
            AL10.alSourcei(source, AL10.AL_BUFFER, 0);
            freeBuffers.clear();
            for (int buffer : buffers) freeBuffers.add(buffer);
        }

        @Override
        public int reclaim() {
            int processed = AL10.alGetSourcei(source, AL10.AL_BUFFERS_PROCESSED);
            for (int i = 0; i < processed; i++) freeBuffers.add(AL10.alSourceUnqueueBuffers(source));
            return processed;
        }

        @Override
        public long playedFrames() {
            return AL10.alGetSourcei(source, AL11.AL_SAMPLE_OFFSET);
        }

        @Override
        public void setGain(float gain) {
            AL10.alSourcef(source, AL10.AL_GAIN, Math.min(gain, MAX_GAIN));
        }

        @Override
        public void setSpeed(float speed) {
            AL10.alSourcef(source, AL10.AL_PITCH, speed);
        }

        @Override
        public void close() {
            if (!sources.remove(this)) return;
            // A buffer can be deleted only after its source.
            AL10.alDeleteSources(source);
            AL10.alDeleteBuffers(buffers);
            AL10.alGetError();
        }
    }
}
