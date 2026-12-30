package com.void2.simplemusicplayer.client;

import com.void2.simplemusicplayer.library.GameMusic;

import java.nio.file.Path;

/** Location of the assets this game was started with. */
public final class GameAssets {
    private static volatile GameMusic music;

    private GameAssets() {}

    /** @param index name of the asset index, null if the launcher did not tell it */
    public static void remember(Path folder, String index) {
        if (index != null) music = new GameMusic(folder.toAbsolutePath().normalize(), index);
    }

    /** @return null if the location is unknown */
    static GameMusic music() {
        return music;
    }
}
