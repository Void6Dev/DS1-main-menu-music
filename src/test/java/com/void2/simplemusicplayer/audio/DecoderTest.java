package com.void2.simplemusicplayer.audio;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

class DecoderTest {
    private static final double TONE_SECONDS = 2;

    @TempDir
    Path folder;

    static Path tone(AudioFileType type) {
        try {
            return Path.of(Objects.requireNonNull(DecoderTest.class.getResource("/audio/tone." + type.extension())).toURI());
        } catch (URISyntaxException e) {
            throw new AssertionError(e);
        }
    }

    @ParameterizedTest
    @EnumSource(AudioFileType.class)
    void decodesWholeFile(AudioFileType type) throws IOException {
        try (AudioDecoder decoder = AudioFileType.openFile(tone(type))) {
            assertEquals(type == AudioFileType.WAV ? 8000 : 44100, decoder.format().sampleRate());
            assertEquals(TONE_SECONDS, decoder.durationSeconds(), 0.1);

            long frames = countFrames(decoder);
            assertEquals(decoder.totalFrames(), frames, 1152 * 2);
            assertEquals(0, decoder.read(buffer(decoder)), "stays at the end");
        }
    }

    @ParameterizedTest
    @EnumSource(AudioFileType.class)
    void producesTheTone(AudioFileType type) throws IOException {
        try (AudioDecoder decoder = AudioFileType.openFile(tone(type))) {
            decoder.seek(decoder.format().toFrames(1));
            ShortBuffer pcm = buffer(decoder);
            int frames = decoder.read(pcm);
            assertEquals(pcm.capacity(), pcm.position(), "a buffer in the middle of the track is filled completely");

            int crossings = 0;
            for (int i = 1; i < frames; i++) {
                short previous = pcm.get((i - 1) * decoder.format().channels());
                if (previous < 0 && pcm.get(i * decoder.format().channels()) >= 0) crossings++;
            }
            assertEquals(440, crossings / decoder.format().toSeconds(frames), 15);
        }
    }

    @ParameterizedTest
    @EnumSource(AudioFileType.class)
    void seeksInBothDirections(AudioFileType type) throws IOException {
        try (AudioDecoder decoder = AudioFileType.openFile(tone(type))) {
            long total = decoder.totalFrames();
            decoder.seek(total / 2);
            assertEquals(total / 2, countFrames(decoder), 1152 * 2);
            decoder.seek(0);
            assertEquals(total, countFrames(decoder), 1152 * 2);
            decoder.seek(total - 1);
            assertTrue(countFrames(decoder) < 1152 * 2);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"broken.ogg", "broken.mp3", "broken.wav"})
    void rejectsGarbage(String name) throws IOException {
        Path file = Files.writeString(folder.resolve(name), "definitely not music ".repeat(200));
        assertThrows(IOException.class, () -> AudioFileType.openFile(file).close());
        Path empty = Files.createFile(folder.resolve("empty_" + name));
        assertThrows(IOException.class, () -> AudioFileType.openFile(empty).close());
    }

    @ParameterizedTest
    @EnumSource(AudioFileType.class)
    void survivesTruncatedFile(AudioFileType type) throws IOException {
        byte[] bytes = Files.readAllBytes(tone(type));
        Path file = Files.write(folder.resolve("cut." + type.extension()), java.util.Arrays.copyOf(bytes, bytes.length * 2 / 3));
        try (AudioDecoder decoder = AudioFileType.openFile(file)) {
            assertTrue(countFrames(decoder) > 0);
        } catch (IOException expected) {
            // Refusing is fine as well, crashing is not.
        }
    }

    @Test
    void mixesSurroundWavDown() throws IOException {
        Path file = folder.resolve("surround.wav");
        int channels = 6;
        int dataBytes = 1000 * channels * 2;
        ByteBuffer wav = ByteBuffer.allocate(44 + dataBytes).order(ByteOrder.LITTLE_ENDIAN);
        wav.put("RIFF".getBytes()).putInt(36 + dataBytes).put("WAVEfmt ".getBytes()).putInt(16);
        wav.putShort((short) 1).putShort((short) channels).putInt(48000).putInt(48000 * channels * 2);
        wav.putShort((short) (channels * 2)).putShort((short) 16).put("data".getBytes()).putInt(dataBytes);
        Files.write(file, wav.array());

        try (AudioDecoder decoder = AudioFileType.openFile(file)) {
            assertEquals(new PcmFormat(2, 48000), decoder.format());
            assertEquals(1000, countFrames(decoder));
        }
    }

    @Test
    void recognizesTypesByName() {
        assertEquals(AudioFileType.MP3, AudioFileType.of("Song.MP3").orElseThrow());
        assertTrue(AudioFileType.of("cover.png").isEmpty());
        assertTrue(AudioFileType.of("ogg").isEmpty());
    }

    private static ShortBuffer buffer(AudioDecoder decoder) {
        return ByteBuffer.allocateDirect(4096 * decoder.format().channels() * 2).order(ByteOrder.nativeOrder()).asShortBuffer();
    }

    private static long countFrames(AudioDecoder decoder) throws IOException {
        long total = 0;
        ShortBuffer pcm = buffer(decoder);
        for (int frames = decoder.read(pcm); frames > 0; frames = decoder.read(pcm.clear())) total += frames;
        return total;
    }
}
