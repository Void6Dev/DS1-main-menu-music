package com.void2.simplemusicplayer;

import com.google.gson.JsonParser;
import com.void2.simplemusicplayer.audio.EqualizerPreset;
import com.void2.simplemusicplayer.client.SortOrder;
import com.void2.simplemusicplayer.config.Crossfade;
import com.void2.simplemusicplayer.config.Situation;
import com.void2.simplemusicplayer.config.ToastPosition;
import com.void2.simplemusicplayer.download.AudioQuality;
import com.void2.simplemusicplayer.download.CoverStyle;
import com.void2.simplemusicplayer.download.DownloadException;
import com.void2.simplemusicplayer.download.DownloadStatus;
import com.void2.simplemusicplayer.download.LengthLimit;
import com.void2.simplemusicplayer.library.TrackSource;
import com.void2.simplemusicplayer.player.RepeatMode;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class TranslationsTest {
    private static final String PREFIX = "gui.simplemusicplayer.";
    private static final String CALL = "Theme.translate(";
    private static final Pattern LITERAL = Pattern.compile("\"([a-z_.]+)\"");

    private static Map<String, String> load(String language) throws IOException {
        String path = "/assets/simplemusicplayer/lang/" + language + ".json";
        try (Reader reader = new InputStreamReader(
                Objects.requireNonNull(TranslationsTest.class.getResourceAsStream(path)), StandardCharsets.UTF_8)) {
            Map<String, String> texts = new TreeMap<>();
            JsonParser.parseReader(reader).getAsJsonObject().entrySet()
                    .forEach(entry -> texts.put(entry.getKey(), entry.getValue().getAsString()));
            return texts;
        }
    }

    private static List<String> sources() throws IOException {
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            List<Path> sources = files.filter(file -> file.toString().endsWith(".java")).toList();
            List<String> texts = new ArrayList<>();
            for (Path source : sources) texts.add(Files.readString(source));
            return texts;
        }
    }

    private static Set<String> literals(String code) {
        return LITERAL.matcher(code).results().map(match -> match.group(1)).collect(Collectors.toCollection(TreeSet::new));
    }

    /** Text between the parentheses of a call that starts at {@code start}. */
    private static String arguments(String code, int start) {
        int depth = 1;
        int end = start;
        for (; depth > 0; end++) {
            if (code.charAt(end) == '(') depth++;
            if (code.charAt(end) == ')') depth--;
        }
        return code.substring(start, end - 1);
    }

    @Test
    void languagesHaveTheSameKeysAndPlaceholders() throws IOException {
        Map<String, String> english = load("en_us");
        Map<String, String> russian = load("ru_ru");
        assertEquals(english.keySet(), russian.keySet());
        english.forEach((key, text) -> assertEquals(text.split("%s", -1).length, russian.get(key).split("%s", -1).length, key));
    }

    @Test
    void everyUsedKeyExists() throws IOException {
        Set<String> keys = load("en_us").keySet();
        for (String code : sources()) {
            for (int call = code.indexOf(CALL); call >= 0; call = code.indexOf(CALL, call + 1)) {
                for (String literal : literals(arguments(code, call + CALL.length()))) {
                    if (literal.endsWith(".")) assertTrue(keys.stream().anyMatch(key -> key.startsWith(PREFIX + literal)), literal);
                    else if (!literal.startsWith(".")) assertKey(keys, literal);
                }
            }
        }
    }

    @Test
    void everyConstantIsTranslated() throws IOException {
        Set<String> keys = load("en_us").keySet();
        for (RepeatMode mode : RepeatMode.values()) assertKey(keys, "repeat." + lower(mode));
        for (EqualizerPreset preset : EqualizerPreset.values()) assertKey(keys, "equalizer.preset." + lower(preset));
        for (ToastPosition position : ToastPosition.values()) assertKey(keys, "settings.position." + lower(position));
        for (Crossfade crossfade : Crossfade.values()) assertKey(keys, "settings.crossfade." + lower(crossfade));
        for (Situation situation : Situation.values()) assertKey(keys, "situation." + lower(situation));
        for (SortOrder order : SortOrder.values()) assertKey(keys, "sort." + lower(order));
        for (AudioQuality quality : AudioQuality.values()) assertKey(keys, "settings.quality." + lower(quality));
        for (CoverStyle style : CoverStyle.values()) assertKey(keys, "settings.covers." + lower(style));
        for (LengthLimit limit : LengthLimit.values()) assertKey(keys, "settings.max_length." + lower(limit));
        for (TrackSource.Kind kind : TrackSource.Kind.values()) assertKey(keys, "empty." + lower(kind));
        for (DownloadException.Reason reason : DownloadException.Reason.values()) assertKey(keys, "download.error." + lower(reason));
        for (DownloadStatus.Phase phase : DownloadStatus.Phase.values()) {
            if (phase != DownloadStatus.Phase.IDLE && phase != DownloadStatus.Phase.FAILED) assertKey(keys, "download.phase." + lower(phase));
        }
    }

    @Test
    void noKeyIsLeftOver() throws IOException {
        Set<String> used = sources().stream().flatMap(code -> literals(code).stream()).collect(Collectors.toSet());
        for (String key : load("en_us").keySet()) {
            if (!key.startsWith(PREFIX)) continue;
            String name = key.substring(PREFIX.length());
            assertTrue(used.contains(name) || used.stream().anyMatch(literal -> literal.endsWith(".") && name.startsWith(literal)), key);
        }
    }

    private static void assertKey(Set<String> keys, String key) {
        assertTrue(keys.contains(PREFIX + key), "No translation for " + key);
    }

    private static String lower(Enum<?> constant) {
        return constant.name().toLowerCase(Locale.ROOT);
    }
}
