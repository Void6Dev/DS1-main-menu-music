package com.void2.simplemusicplayer.config;

import com.void2.simplemusicplayer.SimpleMusicPlayer;
import com.void2.simplemusicplayer.download.AudioQuality;
import com.void2.simplemusicplayer.download.CoverStyle;
import com.void2.simplemusicplayer.download.ExternalTool;
import com.void2.simplemusicplayer.download.ImportOptions;
import com.void2.simplemusicplayer.download.LengthLimit;
import com.void2.simplemusicplayer.platform.ConfigFile;
import com.void2.simplemusicplayer.platform.Platform;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Contents of {@code config/simplemusicplayer-client.toml}. The names of the options are the same since version 1.0.0. */
public final class MusicConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger(MusicConfig.class);
    private static final ConfigFile.Builder BUILDER = new ConfigFile.Builder();

    public static final Option<Boolean> ENABLED = BUILDER
            .comment("Turn off to disable the whole mod")
            .define("enableMenuMusic", true);
    public static final Option<ToastPosition> TOAST_POSITION = BUILDER
            .comment("Corner of the notifications about tracks and of the quick controls")
            .defineEnum("toastPosition", ToastPosition.TOP_LEFT);
    public static final Option<Boolean> RESUME_ON_LAUNCH = BUILDER
            .comment("Continue the last track from where it was left when the game starts")
            .define("resumeOnLaunch", false);
    public static final Option<Boolean> RESPECT_GAME_VOLUME = BUILDER
            .comment("Multiply the volume of the player by the Master and Music sliders of Minecraft",
                    "Disable it to hear the player while the Music slider is at 0")
            .define("respectMusicVolume", true);
    public static final Option<Boolean> LEVEL_VOLUME = BUILDER
            .comment("Make all tracks equally loud while they play. The files stay as they are")
            .define("levelVolume", true);
    public static final Option<Crossfade> CROSSFADE = BUILDER
            .comment("How long the end of a track and the beginning of the next one are heard together")
            .defineEnum("crossfade", Crossfade.SECONDS_4);
    public static final Option<Boolean> PAUSE_FOR_JUKEBOX = BUILDER
            .comment("Pause the music while a jukebox plays nearby")
            .define("pauseForJukebox", true);

    public static final Option<String> ACCENT_COLOR = defineColor("accentColor", "5588FF",
            "Color of highlighted elements, six hexadecimal digits. Examples: FFCC44 yellow, FF5555 red, 44CC88 green");
    public static final Option<String> PANEL_COLOR = defineColor("panelColor", "101010",
            "Color of panels; the shades of buttons and fields are derived from it. Examples: 0D1117, 1A1A2E dark blue");
    public static final Option<String> TEXT_COLOR = defineColor("textColor", "DDDDDD",
            "Color of text; the shades of secondary text are derived from it");
    public static final List<Option<String>> COLORS = List.of(ACCENT_COLOR, PANEL_COLOR, TEXT_COLOR);

    public static final Option<Boolean> PLAY_MENU_TRACK = BUILDER
            .comment("Play own music in the main menu instead of the music of Minecraft")
            .define("playMenuTrack", true);
    /** See {@link MusicChoice#parse}. */
    private static final Map<Situation, Option<String>> SITUATION_MUSIC = defineSituations();
    public static final Option<Boolean> SHOW_MENU_BUTTONS = BUILDER
            .comment("Show the buttons in the main menu and the player in the pause menu")
            .define("showMenuButtons", true);
    public static final Option<Boolean> SHOW_TRACK_TOAST = BUILDER
            .comment("Show a notification when a track starts")
            .define("showTrackToast", true);

    public static final Option<AudioQuality> IMPORT_QUALITY = BUILDER
            .comment("Sound quality of downloaded tracks. One minute takes about 0.7, 1.2 or 1.9 MB")
            .defineEnum("importQuality", AudioQuality.NORMAL);
    public static final Option<CoverStyle> IMPORT_COVERS = BUILDER
            .comment("How covers are saved and shown. Covers of large pixels take the least space")
            .defineEnum("importCovers", CoverStyle.LARGE_PIXELS);
    public static final Option<LengthLimit> IMPORT_MAX_LENGTH = BUILDER
            .comment("Leave out longer tracks when importing a playlist")
            .defineEnum("importMaxLength", LengthLimit.NONE);
    public static final Option<Boolean> IMPORT_ASK = BUILDER
            .comment("Let the user choose which tracks of a playlist to download")
            .define("importAskTracks", true);
    public static final Option<Boolean> IMPORT_PLAYLIST = BUILDER
            .comment("Put the tracks of an imported playlist into a playlist of the same name")
            .define("importPlaylist", true);
    public static final Option<Boolean> IMPORT_PLAYLIST_ICON = BUILDER
            .comment("Use the picture of an imported playlist as its icon")
            .define("importPlaylistIcon", true);
    public static final Option<Boolean> IMPORT_ARTIST = BUILDER
            .comment("Write the artist before the title of downloaded tracks if the site knows the artist")
            .define("importArtist", true);
    public static final Option<Boolean> IMPORT_NORMALIZE = BUILDER
            .comment("Make all downloaded tracks equally loud")
            .define("importNormalize", false);
    public static final Option<Boolean> IMPORT_PLAY = BUILDER
            .comment("Play a single downloaded track at once")
            .define("importPlay", true);

    private static final Option<String> YT_DLP_PATH = BUILDER
            .comment("Absolute path of yt-dlp. Empty: find or install it automatically")
            .define("ytDlpPath", "");
    private static final Option<String> FFMPEG_PATH = BUILDER
            .comment("Absolute path of ffmpeg. Empty: find or install it automatically")
            .define("ffmpegPath", "");

    public static final ConfigFile FILE = BUILDER.build();

    private static boolean unsaved;

    private MusicConfig() {}

    private static Option<String> defineColor(String name, String initial, String comment) {
        return BUILDER.comment(comment).define(name, initial, MusicConfig::isColor);
    }

    private static Map<Situation, Option<String>> defineSituations() {
        Map<Situation, Option<String>> options = new EnumMap<>(Situation.class);
        options.put(Situation.MENU, BUILDER
                .comment("Music of the main menu: a file inside the music folder, \"playlist:\" and the name of a file in the",
                        "folder of the playlists without \".txt\", \"all:\", \"favorites:\", \"game_music:\", or nothing",
                        "Easier to choose in the settings of the player")
                .define("menuTrack", "menu_theme.ogg"));
        BUILDER.comment("Music for places and events in the world, written like menuTrack. If several fit, the first one counts")
                .push("situations");
        for (Situation situation : Situation.values()) {
            if (situation != Situation.MENU) options.put(situation, BUILDER.define(situation.name().toLowerCase(Locale.ROOT), ""));
        }
        BUILDER.pop();
        return options;
    }

    public static MusicChoice musicOf(Situation situation) {
        return MusicChoice.parse(SITUATION_MUSIC.get(situation).get());
    }

    public static void setMusic(Situation situation, MusicChoice choice) {
        set(SITUATION_MUSIC.get(situation), choice.format());
        // The user expects to hear what was just chosen.
        if (situation == Situation.MENU && !choice.isNothing()) set(PLAY_MENU_TRACK, true);
    }

    public static boolean isColor(String text) {
        return text.strip().matches("#?[0-9a-fA-F]{6}");
    }

    /** @return opaque ARGB */
    public static int parseColor(String text) {
        return 0xFF000000 | Integer.parseInt(text.strip().replace("#", ""), 16);
    }

    public static String formatColor(int color) {
        return "%06X".formatted(color & 0xFFFFFF);
    }

    /** Changes an option at once; it reaches the disk with the next {@link #flush()}, since sliders change it rapidly. */
    public static <T> void set(Option<T> option, T value) {
        if (option.get().equals(value)) return;
        option.set(value);
        unsaved = true;
    }

    public static void flush() {
        if (!unsaved) return;
        unsaved = false;
        FILE.save();
    }

    public static Path file() {
        return Platform.configFolder().resolve(SimpleMusicPlayer.MODID + "-client.toml");
    }

    /** The first builds of the mod had a config of another type. */
    public static void migrateOldFile() {
        Path old = Platform.configFolder().resolve(SimpleMusicPlayer.MODID + "-common.toml");
        try {
            if (Files.exists(old) && !Files.exists(file())) Files.move(old, file());
        } catch (IOException e) {
            LOGGER.warn("Unable to take over the settings from {}", old, e);
        }
    }

    public static ImportOptions importOptions() {
        return new ImportOptions(IMPORT_QUALITY.get(), IMPORT_NORMALIZE.get(), IMPORT_COVERS.get(), IMPORT_ARTIST.get(),
                IMPORT_PLAYLIST.get() && IMPORT_PLAYLIST_ICON.get());
    }

    public static String toolPath(ExternalTool tool) {
        return switch (tool) {
            case YT_DLP -> YT_DLP_PATH.get();
            case FFMPEG -> FFMPEG_PATH.get();
        };
    }
}
