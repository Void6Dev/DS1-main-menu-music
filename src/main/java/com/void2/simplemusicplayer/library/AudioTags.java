package com.void2.simplemusicplayer.library;

import com.void2.simplemusicplayer.Java17;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * What an audio file tells about itself: ID3 in MP3, Vorbis comments in OGG, INFO or ID3 in WAV.
 *
 * @param title   empty if unknown
 * @param artist  empty if unknown
 * @param picture the cover in its own format, usually JPEG; empty if there is none or if it was not asked for
 */
public record AudioTags(String title, String artist, byte[] picture) {
    public static final AudioTags NONE = new AudioTags("", "", new byte[0]);

    /** Neither a text nor a cover is this large; a damaged file may claim anything. */
    private static final int MAX_TEXT_BYTES = 1 << 16;
    private static final int MAX_PICTURE_BYTES = 16 << 20;
    private static final int FRONT_COVER = 3;
    private static final int ID3V1_SIZE = 128;

    /** Reads the texts only and skips the cover, so a whole library is read quickly. */
    public static AudioTags readTexts(Path file) throws IOException {
        return read(file, false);
    }

    public static AudioTags readAll(Path file) throws IOException {
        return read(file, true);
    }

    /** "Artist - Song", or as much of it as is known. */
    public String fullTitle() {
        return title.isEmpty() || artist.isEmpty() ? title : artist + " - " + title;
    }

    private static AudioTags read(Path file, boolean withPicture) throws IOException {
        Collector found = new Collector(withPicture);
        try (InputStream stream = new BufferedInputStream(Files.newInputStream(file))) {
            switch (MusicPaths.extension(file).toLowerCase(Locale.ROOT)) {
                case "mp3" -> readId3(new DataInputStream(stream), found);
                case "ogg" -> readVorbis(stream, found);
                case "wav" -> readWav(new DataInputStream(stream), found);
                default -> { }
            }
        } catch (EOFException e) {
            // The file ends in the middle of the tags; what was read before is still good.
        }
        if (found.title.isEmpty() && MusicPaths.extension(file).equalsIgnoreCase("mp3")) readId3v1(file, found);
        return found.result();
    }

    private static final class Collector {
        final boolean withPicture;
        String title = "";
        String artist = "";
        byte[] picture = new byte[0];
        boolean frontCover;

        Collector(boolean withPicture) {
            this.withPicture = withPicture;
        }

        void addPicture(int type, byte[] data) {
            if (data.length == 0 || frontCover || picture.length > 0 && type != FRONT_COVER) return;
            picture = data;
            frontCover = type == FRONT_COVER;
        }

        AudioTags result() {
            return new AudioTags(title, artist, picture);
        }
    }

    // ---- ID3 ----

    private static void readId3(DataInputStream file, Collector found) throws IOException {
        byte[] header = file.readNBytes(10);
        if (header.length < 10 || header[0] != 'I' || header[1] != 'D' || header[2] != '3') return;
        int version = header[3];
        int flags = header[5];
        int size = syncSafe(header, 6);
        InputStream body = new LimitedStream(file, size);
        // Zero bytes were put into the tag so that no part of it looks like sound.
        if ((flags & 0x80) != 0 && version < 4) body = new ByteArrayInputStream(withoutStuffing(body.readNBytes(Math.min(size, MAX_PICTURE_BYTES))));
        DataInputStream frames = new DataInputStream(body);
        if ((flags & 0x40) != 0 && version > 2) {
            byte[] length = frames.readNBytes(4);
            frames.skipNBytes(version == 4 ? Math.max(0, syncSafe(length, 0) - 4) : ByteBuffer.wrap(length).getInt());
        }
        while (readId3Frame(frames, version, found)) { }
    }

    /** Returns false at the end of the tag. */
    private static boolean readId3Frame(DataInputStream frames, int version, Collector found) throws IOException {
        byte[] header = frames.readNBytes(version == 2 ? 6 : 10);
        if (header.length < (version == 2 ? 6 : 10) || header[0] == 0) return false;
        String name = new String(header, 0, version == 2 ? 3 : 4, StandardCharsets.ISO_8859_1);
        int size;
        if (version == 2) size = (header[3] & 0xFF) << 16 | (header[4] & 0xFF) << 8 | header[5] & 0xFF;
        else size = version == 4 && isSyncSafe(header, 4) ? syncSafe(header, 4) : ByteBuffer.wrap(header, 4, 4).getInt();
        if (size < 0) return false;
        int flags = version == 2 ? 0 : header[9];

        boolean text = List.of("TT2", "TIT2", "TP1", "TPE1").contains(name);
        boolean picture = found.withPicture && (name.equals("PIC") || name.equals("APIC"));
        boolean unreadable = version == 4 ? (flags & 0x0C) != 0 : (flags & 0xC0) != 0;
        if (!text && !picture || unreadable || size > (text ? MAX_TEXT_BYTES : MAX_PICTURE_BYTES)) {
            frames.skipNBytes(size);
            return true;
        }
        byte[] data = frames.readNBytes(size);
        if (version == 4 && (flags & 0x01) != 0 && data.length > 4) data = Arrays.copyOfRange(data, 4, data.length);
        if (version == 4 && (flags & 0x02) != 0) data = withoutStuffing(data);
        if (data.length < 2) return true;
        if (picture) readId3Picture(data, version, found);
        else if (name.startsWith("TT") || name.equals("TIT2")) found.title = id3Text(data);
        else found.artist = id3Text(data);
        return true;
    }

    /** One byte for the encoding, the MIME type, the kind of the picture, a description and the picture itself. */
    private static void readId3Picture(byte[] data, int version, Collector found) {
        int position = 1;
        if (version == 2) position += 3;
        else position = endOfText(data, position, false);
        if (position >= data.length) return;
        int type = data[position] & 0xFF;
        boolean wide = data[0] == 1 || data[0] == 2;
        int start = endOfText(data, position + 1, wide);
        if (start < data.length) found.addPicture(type, Arrays.copyOfRange(data, start, data.length));
    }

    /** Index after the zero that ends a text. */
    private static int endOfText(byte[] data, int start, boolean wide) {
        int step = wide ? 2 : 1;
        for (int i = start; i + step <= data.length; i += step) {
            if (data[i] == 0 && (!wide || data[i + 1] == 0)) return i + step;
        }
        return data.length;
    }

    private static String id3Text(byte[] data) {
        byte[] text = Arrays.copyOfRange(data, 1, data.length);
        String decoded = switch (data[0]) {
            case 1 -> new String(text, StandardCharsets.UTF_16);
            case 2 -> new String(text, StandardCharsets.UTF_16BE);
            case 3 -> new String(text, StandardCharsets.UTF_8);
            default -> guess(text);
        };
        // Several artists are separated by zeros, and each one may start with a byte order mark.
        return Arrays.stream(decoded.split("\0")).map(part -> clean(part.replace("\uFEFF", ""))).filter(part -> !part.isEmpty())
                .collect(Collectors.joining(", "));
    }

    private static void readId3v1(Path file, Collector found) throws IOException {
        try (RandomAccessFile access = new RandomAccessFile(file.toFile(), "r")) {
            if (access.length() < ID3V1_SIZE) return;
            access.seek(access.length() - ID3V1_SIZE);
            byte[] tag = new byte[ID3V1_SIZE];
            access.readFully(tag);
            if (tag[0] != 'T' || tag[1] != 'A' || tag[2] != 'G') return;
            found.title = clean(guess(untilZero(Arrays.copyOfRange(tag, 3, 33))));
            if (found.artist.isEmpty()) found.artist = clean(guess(untilZero(Arrays.copyOfRange(tag, 33, 63))));
        }
    }

    private static boolean isSyncSafe(byte[] data, int offset) {
        return (data[offset] | data[offset + 1] | data[offset + 2] | data[offset + 3]) >= 0;
    }

    private static int syncSafe(byte[] data, int offset) {
        return (data[offset] & 0x7F) << 21 | (data[offset + 1] & 0x7F) << 14 | (data[offset + 2] & 0x7F) << 7 | data[offset + 3] & 0x7F;
    }

    private static byte[] withoutStuffing(byte[] data) {
        ByteArrayOutputStream plain = new ByteArrayOutputStream(data.length);
        for (int i = 0; i < data.length; i++) {
            plain.write(data[i]);
            if ((data[i] & 0xFF) == 0xFF && i + 1 < data.length && data[i + 1] == 0) i++;
        }
        return plain.toByteArray();
    }

    // ---- Vorbis comments ----

    private static void readVorbis(InputStream file, Collector found) throws IOException {
        OggPackets packets = new OggPackets(file);
        packets.nextPacket();
        packets.nextPacket();
        byte[] start = packets.readNBytes(7);
        if (start.length < 7 || start[0] != 3 || start[1] != 'v') return;
        DataInputStream comments = new DataInputStream(packets);
        comments.skipNBytes(littleEndian(comments));
        int count = littleEndian(comments);
        for (int i = 0; i < count; i++) {
            int length = littleEndian(comments);
            byte[] beginning = comments.readNBytes(Math.min(length, 32));
            String text = new String(beginning, StandardCharsets.ISO_8859_1);
            String name = text.substring(0, Math.max(0, text.indexOf('='))).toUpperCase(Locale.ROOT);
            boolean known = name.equals("TITLE") || name.equals("ARTIST");
            boolean picture = found.withPicture && name.equals("METADATA_BLOCK_PICTURE");
            int left = length - beginning.length;
            if (left < 0 || !known && !picture || length > (known ? MAX_TEXT_BYTES : 2 * MAX_PICTURE_BYTES)) {
                comments.skipNBytes(left);
                continue;
            }
            byte[] rest = comments.readNBytes(left);
            byte[] value = new byte[length - name.length() - 1];
            int copied = beginning.length - name.length() - 1;
            System.arraycopy(beginning, name.length() + 1, value, 0, copied);
            System.arraycopy(rest, 0, value, copied, rest.length);
            if (picture) readFlacPicture(value, found);
            else if (name.equals("TITLE") && found.title.isEmpty()) found.title = clean(new String(value, StandardCharsets.UTF_8));
            else if (name.equals("ARTIST")) found.artist = joined(found.artist, clean(new String(value, StandardCharsets.UTF_8)));
        }
    }

    private static String joined(String first, String second) {
        return first.isEmpty() || second.isEmpty() ? first + second : first + ", " + second;
    }

    private static void readFlacPicture(byte[] base64, Collector found) {
        try {
            ByteBuffer block = ByteBuffer.wrap(Base64.getMimeDecoder().decode(base64));
            int type = block.getInt();
            block.position(block.position() + 4 + block.getInt(block.position())); // MIME type
            block.position(block.position() + 4 + block.getInt(block.position())); // description
            block.position(block.position() + 16); // size and colors
            byte[] data = new byte[Java17.clamp(block.getInt(), 0, block.remaining())];
            block.get(data);
            found.addPicture(type, data);
        } catch (RuntimeException e) {
            // A damaged picture is as good as none.
        }
    }

    private static int littleEndian(DataInputStream stream) throws IOException {
        int value = Integer.reverseBytes(stream.readInt());
        if (value < 0) throw new EOFException("Impossible length");
        return value;
    }

    // ---- WAV ----

    private static void readWav(DataInputStream file, Collector found) throws IOException {
        byte[] header = file.readNBytes(12);
        if (header.length < 12 || !new String(header, 8, 4, StandardCharsets.ISO_8859_1).equals("WAVE")) return;
        while (true) {
            byte[] name = file.readNBytes(4);
            if (name.length < 4) return;
            int size = littleEndian(file);
            LimitedStream chunk = new LimitedStream(file, size);
            switch (new String(name, StandardCharsets.ISO_8859_1)) {
                case "LIST" -> readInfo(new DataInputStream(chunk), found);
                case "id3 ", "ID3 " -> readId3(new DataInputStream(chunk), found);
                default -> { }
            }
            file.skipNBytes(chunk.left + (size & 1));
        }
    }

    private static void readInfo(DataInputStream list, Collector found) throws IOException {
        if (!new String(list.readNBytes(4), StandardCharsets.ISO_8859_1).equals("INFO")) return;
        while (true) {
            byte[] name = list.readNBytes(4);
            if (name.length < 4) return;
            int size = littleEndian(list);
            byte[] value = size > MAX_TEXT_BYTES ? new byte[0] : list.readNBytes(size);
            String text = clean(guess(untilZero(value)));
            switch (new String(name, StandardCharsets.ISO_8859_1)) {
                case "INAM" -> found.title = text;
                case "IART" -> found.artist = text;
                default -> { }
            }
            list.skipNBytes(size - value.length + (size & 1));
        }
    }

    // ---- texts ----

    /**
     * Decodes a text without a declared encoding. Officially it is Latin-1, but Russian files have Windows-1251 there,
     * and newer programs write UTF-8.
     */
    static String guess(byte[] text) {
        int foreign = 0;
        int latin = 0;
        for (byte character : text) {
            if (character < 0) foreign++;
            else if (Character.isLetter(character)) latin++;
        }
        if (foreign == 0) return new String(text, StandardCharsets.US_ASCII);
        try {
            return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(text)).toString();
        } catch (CharacterCodingException e) {
            // Western languages have few letters with accents among the plain ones.
            boolean cyrillic = foreign > latin && Charset.isSupported("windows-1251");
            return new String(text, cyrillic ? Charset.forName("windows-1251") : StandardCharsets.ISO_8859_1);
        }
    }

    private static byte[] untilZero(byte[] text) {
        int end = 0;
        while (end < text.length && text[end] != 0) end++;
        return Arrays.copyOf(text, end);
    }

    private static String clean(String text) {
        return text.replaceAll("\\p{Cntrl}+", " ").strip();
    }

    // ---- streams ----

    /** Ends after a number of bytes, whatever comes then. */
    private static final class LimitedStream extends InputStream {
        private final InputStream source;
        long left;

        LimitedStream(InputStream source, long limit) {
            this.source = source;
            this.left = limit;
        }

        @Override
        public int read() throws IOException {
            if (left <= 0) return -1;
            int value = source.read();
            if (value >= 0) left--;
            return value;
        }

        @Override
        public int read(byte[] target, int offset, int length) throws IOException {
            if (length == 0) return 0;
            if (left <= 0) return -1;
            int count = source.read(target, offset, (int) Math.min(length, left));
            if (count > 0) left -= count;
            return count;
        }

        @Override
        public long skip(long count) throws IOException {
            long skipped = source.skip(Math.min(count, left));
            left -= skipped;
            return skipped;
        }
    }

    /** Reads one packet of an OGG file after another; a packet may be spread over many pages. */
    private static final class OggPackets extends InputStream {
        private final DataInputStream file;
        /** Sizes of the pieces of the page that are not read yet. A packet ends with a piece smaller than 255 bytes. */
        private final List<Integer> pieces = new ArrayList<>();
        private int left;
        private boolean lastPiece = true;

        OggPackets(InputStream file) {
            this.file = new DataInputStream(file);
        }

        /** Skips the rest of the current packet. */
        void nextPacket() throws IOException {
            while (!lastPiece || left > 0) {
                file.skipNBytes(left);
                left = 0;
                if (!lastPiece) nextPiece();
            }
            nextPiece();
        }

        private void nextPiece() throws IOException {
            while (pieces.isEmpty()) {
                byte[] header = file.readNBytes(27);
                if (header.length < 27 || header[0] != 'O' || header[1] != 'g') throw new EOFException("No more pages");
                for (byte size : file.readNBytes(header[26] & 0xFF)) pieces.add(size & 0xFF);
            }
            left = pieces.remove(0);
            lastPiece = left < 255;
        }

        private boolean isAtEnd() throws IOException {
            while (left == 0) {
                if (lastPiece) return true;
                nextPiece();
            }
            return false;
        }

        @Override
        public int read() throws IOException {
            if (isAtEnd()) return -1;
            left--;
            return file.readUnsignedByte();
        }

        @Override
        public int read(byte[] target, int offset, int length) throws IOException {
            if (length == 0) return 0;
            if (isAtEnd()) return -1;
            int count = file.read(target, offset, Math.min(length, left));
            if (count > 0) left -= count;
            return count;
        }
    }
}
