package com.void2.simplemusicplayer.player;

import com.void2.simplemusicplayer.audio.EqualizerSettings;
import com.void2.simplemusicplayer.library.SafeFiles;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Contents of {@code state.properties}; the keys are the same since version 1.0.0.
 *
 * @param lastTrack    absolute path of the track played last, empty if there is none
 * @param lastPosition where it was left, from 0 to 1
 */
public record PlayerState(PlayerSettings settings, String lastTrack, double lastPosition) {
    private static final Logger LOGGER = LoggerFactory.getLogger(PlayerState.class);
    private static final PlayerState INITIAL = new PlayerState(PlayerSettings.DEFAULT, "", 0);

    public static PlayerState read(Path file) {
        if (!Files.isRegularFile(file)) return INITIAL;
        Properties values = new Properties();
        try {
            values.load(new StringReader(SafeFiles.read(file)));
        } catch (IOException | IllegalArgumentException e) {
            LOGGER.warn("Unable to read {}: {}", file, e.toString());
            return INITIAL;
        }
        PlayerSettings normal = PlayerSettings.DEFAULT;
        RepeatMode[] modes = RepeatMode.values();
        return new PlayerState(new PlayerSettings(
                get(values, "volume", Float::parseFloat, normal.volume()),
                get(values, "muted", Boolean::parseBoolean, normal.muted()),
                get(values, "shuffle", Boolean::parseBoolean, normal.shuffle()),
                modes[Math.floorMod(get(values, "repeatMode", Integer::parseInt, 0), modes.length)],
                get(values, "speed", Float::parseFloat, normal.speed()),
                new EqualizerSettings(
                        get(values, "equalizer", Boolean::parseBoolean, false),
                        get(values, "equalizerPreamp", Float::parseFloat, 0f),
                        get(values, "equalizerGains", PlayerState::parseGains, List.of()))),
                values.getProperty("lastTrack", ""),
                get(values, "lastPosition", Double::parseDouble, 0.0));
    }

    public void write(Path file) throws IOException {
        Properties values = new Properties();
        values.setProperty("volume", Float.toString(settings.volume()));
        values.setProperty("muted", Boolean.toString(settings.muted()));
        values.setProperty("shuffle", Boolean.toString(settings.shuffle()));
        values.setProperty("repeatMode", Integer.toString(settings.repeat().ordinal()));
        values.setProperty("speed", Float.toString(settings.speed()));
        values.setProperty("equalizer", Boolean.toString(settings.equalizer().enabled()));
        values.setProperty("equalizerPreamp", Float.toString(settings.equalizer().preamp()));
        values.setProperty("equalizerGains",
                settings.equalizer().gains().stream().map(String::valueOf).collect(Collectors.joining(",")));
        values.setProperty("lastTrack", lastTrack);
        values.setProperty("lastPosition", Double.toString(lastPosition));
        StringWriter text = new StringWriter();
        values.store(text, "SimpleMusicPlayer state");
        SafeFiles.write(file, text.toString());
    }

    private static <T> T get(Properties values, String key, Function<String, T> parser, T fallback) {
        String text = values.getProperty(key);
        if (text == null) return fallback;
        try {
            return parser.apply(text.strip());
        } catch (IllegalArgumentException e) {
            LOGGER.warn("Ignoring {}={} in the player state", key, text);
            return fallback;
        }
    }

    private static List<Float> parseGains(String text) {
        return Arrays.stream(text.split(",")).map(String::strip).map(Float::parseFloat).toList();
    }
}
