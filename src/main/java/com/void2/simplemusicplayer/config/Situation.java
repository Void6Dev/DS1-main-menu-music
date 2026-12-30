package com.void2.simplemusicplayer.config;

/**
 * Where the user is or what happens there. If several situations fit, the first one with music of its own counts, so
 * the rare ones come before the common ones.
 */
public enum Situation {
    MENU(5, 0),
    BOSS(1.5f, 0),
    NETHER(4, 1),
    END(4, 1),
    CAVE(4, 5),
    NIGHT(6, 5),
    OCEAN(4, 5),
    SNOW(4, 5),
    DESERT(4, 5),
    JUNGLE(4, 5),
    SWAMP(4, 5),
    MOUNTAIN(4, 5),
    FOREST(4, 5),
    /** Anywhere else in a world. */
    WORLD(4, 5);

    private final float fadeSeconds;
    private final int delaySeconds;

    Situation(float fadeSeconds, int delaySeconds) {
        this.fadeSeconds = fadeSeconds;
        this.delaySeconds = delaySeconds;
    }

    /** How long the music before fades into the one of this situation. */
    public float fadeSeconds() {
        return fadeSeconds;
    }

    /** How long the situation has to last before its music starts; otherwise it would change at every border. */
    public int delaySeconds() {
        return delaySeconds;
    }
}
