package com.void2.simplemusicplayer.library;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Executor;

/** Values read from the files of tracks, each one in the background the first time it is asked for. */
public final class TrackCache<V> {
    @FunctionalInterface
    public interface Loader<V> {
        V load(Track track) throws IOException;
    }

    private record FileVersion(Path file, long modified) {}

    private static final Logger LOGGER = LoggerFactory.getLogger(TrackCache.class);

    private final Executor background;
    private final Loader<V> loader;
    private final Map<FileVersion, Optional<V>> values;
    private int loadedCount;

    /** @param capacity how many values to keep; the ones not used for the longest time are dropped */
    public TrackCache(Executor background, int capacity, Loader<V> loader) {
        this.background = background;
        this.loader = loader;
        this.values = new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<FileVersion, Optional<V>> eldest) {
                return size() > capacity;
            }
        };
    }

    /** @return empty while the value is being read or if the file is unreadable */
    public synchronized Optional<V> get(Track track) {
        FileVersion version = new FileVersion(track.file(), track.modified());
        Optional<V> known = values.get(version);
        if (known != null) return known;
        values.put(version, Optional.empty());
        background.execute(() -> load(track, version));
        return Optional.empty();
    }

    /** Grows with every value that becomes available; tells when to look again. */
    public synchronized int loadedCount() {
        return loadedCount;
    }

    private void load(Track track, FileVersion version) {
        try {
            V value = loader.load(track);
            synchronized (this) {
                values.put(version, Optional.of(value));
                loadedCount++;
            }
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Unable to read {}: {}", track.file(), e.toString());
        }
    }
}
