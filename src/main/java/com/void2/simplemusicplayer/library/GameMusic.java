package com.void2.simplemusicplayer.library;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Finds the soundtrack of Minecraft among its downloaded assets.
 *
 * @param assets folder with {@code indexes} and {@code objects}
 * @param index  name of the asset index of this game version
 */
public record GameMusic(Path assets, String index) {
    private static final Logger LOGGER = LoggerFactory.getLogger(GameMusic.class);
    private static final String MUSIC_PREFIX = "minecraft/sounds/music/";

    List<Track> find(MusicPaths paths) {
        Path indexFile = assets.resolve("indexes").resolve(index + ".json");
        List<Track> tracks = new ArrayList<>();
        try (Reader reader = Files.newBufferedReader(indexFile)) {
            JsonObject objects = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("objects");
            for (Map.Entry<String, JsonElement> entry : objects.entrySet()) {
                if (!entry.getKey().startsWith(MUSIC_PREFIX) || !entry.getKey().endsWith(".ogg")) continue;
                String hash = entry.getValue().getAsJsonObject().get("hash").getAsString();
                Path file = assets.resolve("objects").resolve(hash.substring(0, 2)).resolve(hash);
                if (Files.isRegularFile(file)) {
                    tracks.add(new Track(hash, file, readableName(entry.getKey()), paths.coverFile(hash), 0, 0));
                }
            }
        } catch (IOException | JsonParseException | IllegalStateException | NullPointerException e) {
            LOGGER.warn("Unable to find the music of the game in {}: {}", indexFile, e.toString());
        }
        tracks.sort(Comparator.comparing(Track::title));
        return List.copyOf(tracks);
    }

    /** "minecraft/sounds/music/game/a_familiar_room.ogg" becomes "A Familiar Room". */
    static String readableName(String asset) {
        String name = asset.substring(asset.lastIndexOf('/') + 1, asset.lastIndexOf('.'));
        StringBuilder readable = new StringBuilder();
        for (String word : name.replaceAll("([a-zA-Z])([0-9])", "$1 $2").split("[_ ]+")) {
            if (word.isEmpty()) continue;
            if (!readable.isEmpty()) readable.append(' ');
            readable.append(word.substring(0, 1).toUpperCase(Locale.ROOT)).append(word.substring(1).toLowerCase(Locale.ROOT));
        }
        return readable.toString();
    }
}
