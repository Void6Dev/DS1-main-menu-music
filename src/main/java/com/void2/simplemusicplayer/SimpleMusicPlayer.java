package com.void2.simplemusicplayer;

import com.void2.simplemusicplayer.client.MusicClient;
import com.void2.simplemusicplayer.client.gui.SettingsScreen;
import com.void2.simplemusicplayer.config.MusicConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * Start of the mod. The entry point the mod loader calls is {@code ModEntry} in the {@code platform} package, which each
 * version of Minecraft has its own copy of; everything outside of that package is common to all versions.
 */
public final class SimpleMusicPlayer {
    public static final String MODID = "simplemusicplayer";

    /** Created once the config is loaded; null before that. */
    private static MusicClient client;

    private SimpleMusicPlayer() {}

    /** Has to be called before the mod loader reads the config. */
    public static void prepare() {
        MusicConfig.migrateOldFile();
    }

    /** Has to be called on the main thread once the config is loaded. */
    public static void start() {
        client = MusicClient.start(Minecraft.getInstance());
    }

    /** The game has just opened its sound device, maybe another one than before. */
    public static void onSoundEngineLoaded() {
        if (client != null) client.player().reopenOutput();
    }

    public static Screen createSettings(Screen parent) {
        return new SettingsScreen(parent, client);
    }
}
