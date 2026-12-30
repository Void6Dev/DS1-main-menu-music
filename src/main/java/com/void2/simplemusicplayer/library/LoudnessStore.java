package com.void2.simplemusicplayer.library;

import com.void2.simplemusicplayer.audio.Loudness;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashMap;
import java.util.Map;

/** Remembers how loud tracks are, because measuring one means decoding all of it. May be used from any thread. */
public final class LoudnessStore {
    private record Entry(long modified, Loudness loudness) {}

    private static final Logger LOGGER = LoggerFactory.getLogger(LoudnessStore.class);

    private final Path file;
    /** By the key of the track; null until it is needed for the first time. */
    private Map<String, Entry> known;

    public LoudnessStore(Path file) {
        this.file = file;
    }

    public Loudness get(Track track) throws IOException {
        Loudness remembered = find(track);
        if (remembered != null) return remembered;
        Loudness measured = Loudness.measure(track.file());
        remember(track, measured);
        return measured;
    }

    private synchronized Loudness find(Track track) {
        if (known == null) known = read();
        Entry entry = known.get(track.key());
        return entry != null && entry.modified == track.modified() ? entry.loudness : null;
    }

    private synchronized void remember(Track track, Loudness loudness) {
        known.put(track.key(), new Entry(track.modified(), loudness));
        try {
            Files.writeString(file, loudness.lufs() + " " + loudness.peak() + " " + track.modified() + " " + track.key() + "\n",
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            LOGGER.warn("Unable to write {}: {}", file, e.toString());
        }
    }

    /** Later lines replace earlier ones about the same track. */
    private Map<String, Entry> read() {
        Map<String, Entry> entries = new HashMap<>();
        if (!Files.isRegularFile(file)) return entries;
        try {
            for (String line : SafeFiles.read(file).lines().toList()) {
                String[] parts = line.split(" ", 4);
                if (parts.length < 4) continue;
                try {
                    entries.put(parts[3], new Entry(Long.parseLong(parts[2]),
                            new Loudness(Double.parseDouble(parts[0]), Double.parseDouble(parts[1]))));
                } catch (NumberFormatException e) {
                    LOGGER.warn("Unreadable line in {}: {}", file, line);
                }
            }
        } catch (IOException e) {
            LOGGER.warn("Unable to read {}: {}", file, e.toString());
        }
        return entries;
    }
}
