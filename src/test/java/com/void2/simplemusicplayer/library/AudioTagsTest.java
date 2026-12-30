package com.void2.simplemusicplayer.library;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

/** The files tagged.* were written by ffmpeg, the others are put together here. */
class AudioTagsTest {
    @TempDir
    Path folder;

    private static Path tagged(String extension) throws URISyntaxException {
        return Path.of(Objects.requireNonNull(AudioTagsTest.class.getResource("/audio/tagged." + extension)).toURI());
    }

    private Path file(String name, byte[]... parts) throws IOException {
        return Files.write(folder.resolve(name), join(parts));
    }

    private static byte[] join(byte[]... parts) {
        ByteArrayOutputStream joined = new ByteArrayOutputStream();
        for (byte[] part : parts) joined.writeBytes(part);
        return joined.toByteArray();
    }

    private static byte[] ascii(String text) {
        return text.getBytes(StandardCharsets.ISO_8859_1);
    }

    private static byte[] syncSafe(int size) {
        return new byte[] {(byte) (size >> 21 & 0x7F), (byte) (size >> 14 & 0x7F), (byte) (size >> 7 & 0x7F), (byte) (size & 0x7F)};
    }

    private static byte[] tag(int version, int flags, byte[]... frames) {
        byte[] body = join(frames);
        return join(ascii("ID3"), new byte[] {(byte) version, 0, (byte) flags}, syncSafe(body.length), body);
    }

    private static byte[] frame(String name, int encoding, byte[] text) {
        byte[] size = ByteBuffer.allocate(4).putInt(text.length + 1).array();
        return join(ascii(name), size, new byte[] {0, 0, (byte) encoding}, text);
    }

    @ParameterizedTest
    @ValueSource(strings = {"mp3", "ogg"})
    void readsTextsAndCover(String extension) throws IOException, URISyntaxException {
        AudioTags tags = AudioTags.readAll(tagged(extension));
        assertEquals("Кино - Кукушка", tags.fullTitle());
        assertEquals(40, ImageIO.read(new ByteArrayInputStream(tags.picture())).getWidth());
        assertEquals(0, AudioTags.readTexts(tagged(extension)).picture().length, "covers are only read on demand");
    }

    @Test
    void readsWav() throws IOException, URISyntaxException {
        assertEquals("Motoi Sakuraba - Gwyn", AudioTags.readAll(tagged("wav")).fullTitle());
    }

    @Test
    void readsEveryEncoding() throws IOException {
        Path file = file("a.mp3", tag(3, 0,
                frame("TPE1", 1, join(new byte[] {(byte) 0xFF, (byte) 0xFE}, "Ария".getBytes(StandardCharsets.UTF_16LE))),
                frame("TALB", 0, ascii("Album")),
                frame("TIT2", 0, "Штиль".getBytes(Charset.forName("windows-1251")))));
        assertEquals("Ария - Штиль", AudioTags.readTexts(file).fullTitle());
        assertEquals("Café del Mar", AudioTags.guess(ascii("Café del Mar")));
        assertEquals("Штиль", AudioTags.guess("Штиль".getBytes(StandardCharsets.UTF_8)));

        Path several = file("b.mp3", tag(4, 0, frame("TPE1", 3, "A\0B\0".getBytes(StandardCharsets.UTF_8))));
        assertEquals("A, B", AudioTags.readTexts(several).artist());
        assertEquals("", AudioTags.readTexts(several).fullTitle(), "an artist alone is not a title");
    }

    @Test
    void readsOldTags() throws IOException {
        byte[] end = Arrays.copyOf(ascii("TAGOld song"), 128);
        System.arraycopy(ascii("Somebody"), 0, end, 33, 8);
        assertEquals("Somebody - Old song", AudioTags.readTexts(file("old.mp3", new byte[500], end)).fullTitle());

        byte[] title = join(ascii("TT2"), new byte[] {0, 0, 5, 0}, ascii("Tiny"));
        assertEquals("Tiny", AudioTags.readTexts(file("older.mp3", tag(2, 0, title))).title());
    }

    @Test
    void prefersTheFrontCover() throws IOException {
        byte[] back = frame("APIC", 0, join(ascii("image/png\0"), new byte[] {4, 0}, ascii("back")));
        byte[] front = frame("APIC", 0, join(ascii("image/png\0"), new byte[] {3, 0}, ascii("front")));
        assertArrayEquals(ascii("front"), AudioTags.readAll(file("a.mp3", tag(3, 0, back, front, back))).picture());
        // Stuffed: a zero after every 0xFF.
        byte[] stuffed = frame("APIC", 0, join(ascii("image/png\0"), new byte[] {3, 0, (byte) 0xFF, 0, 0x10}));
        assertArrayEquals(new byte[] {(byte) 0xFF, 0x10}, Arrays.copyOf(AudioTags.readAll(file("b.mp3", tag(3, 0x80,
                stuffed))).picture(), 2));
    }

    @ParameterizedTest
    @ValueSource(strings = {"mp3", "ogg", "wav"})
    void survivesDamagedFiles(String extension) throws IOException, URISyntaxException {
        byte[] whole = Files.readAllBytes(tagged(extension));
        for (int length = 0; length < Math.min(whole.length, 1200); length += 7) {
            AudioTags.readAll(file("cut." + extension, Arrays.copyOf(whole, length)));
        }
        byte[] wrong = whole.clone();
        for (int i = 4; i < Math.min(wrong.length, 600); i += 5) {
            wrong[i] = (byte) 0xFF;
            Path file = file("wrong." + extension, wrong);
            try {
                AudioTags.readAll(file);
            } catch (IOException | RuntimeException e) {
                fail("Byte " + i, e);
            }
        }
    }
}
