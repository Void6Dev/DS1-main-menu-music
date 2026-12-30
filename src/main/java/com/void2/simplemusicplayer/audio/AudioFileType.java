package com.void2.simplemusicplayer.audio;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/** Every playable format. To support a new one, write an {@link AudioDecoder} and add a constant here. */
public enum AudioFileType {
    OGG("ogg", OggDecoder::new),
    MP3("mp3", Mp3Decoder::new),
    WAV("wav", WavDecoder::new);

    private final String extension;
    private final Opener opener;

    AudioFileType(String extension, Opener opener) {
        this.extension = extension;
        this.opener = opener;
    }

    public String extension() {
        return extension;
    }

    public AudioDecoder open(Path file) throws IOException {
        return opener.open(file);
    }

    public static Optional<AudioFileType> of(String fileName) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        for (AudioFileType type : values()) {
            if (lower.endsWith("." + type.extension)) return Optional.of(type);
        }
        return Optional.empty();
    }

    public static AudioDecoder openFile(Path file) throws IOException {
        return of(file.getFileName().toString()).or(() -> hasOggHeader(file) ? Optional.of(OGG) : Optional.empty())
                .orElseThrow(() -> new IOException("Unsupported audio format: " + file.getFileName()))
                .open(file);
    }

    /** Music of the game itself is stored in files without an extension. */
    private static boolean hasOggHeader(Path file) {
        try (InputStream stream = Files.newInputStream(file)) {
            return Arrays.equals(stream.readNBytes(4), new byte[]{'O', 'g', 'g', 'S'});
        } catch (IOException e) {
            return false;
        }
    }

    @FunctionalInterface
    private interface Opener {
        AudioDecoder open(Path file) throws IOException;
    }
}
