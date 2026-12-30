package com.void2.simplemusicplayer.player;

import com.void2.simplemusicplayer.Java17;
import com.void2.simplemusicplayer.audio.EqualizerSettings;

/** Player state that is remembered between game launches. */
public record PlayerSettings(float volume, boolean muted, boolean shuffle, RepeatMode repeat, float speed, EqualizerSettings equalizer) {
    public static final float MIN_SPEED = 0.25f;
    public static final float MAX_SPEED = 3f;
    public static final PlayerSettings DEFAULT = new PlayerSettings(1f, false, false, RepeatMode.OFF, 1f, EqualizerSettings.DEFAULT);

    public PlayerSettings {
        volume = Float.isFinite(volume) ? Java17.clamp(volume, 0f, 1f) : 1f;
        speed = Float.isFinite(speed) ? Java17.clamp(speed, MIN_SPEED, MAX_SPEED) : 1f;
    }

    public PlayerSettings withVolume(float volume) {
        return new PlayerSettings(volume, muted, shuffle, repeat, speed, equalizer);
    }

    public PlayerSettings withMuted(boolean muted) {
        return new PlayerSettings(volume, muted, shuffle, repeat, speed, equalizer);
    }

    public PlayerSettings withShuffle(boolean shuffle) {
        return new PlayerSettings(volume, muted, shuffle, repeat, speed, equalizer);
    }

    public PlayerSettings withRepeat(RepeatMode repeat) {
        return new PlayerSettings(volume, muted, shuffle, repeat, speed, equalizer);
    }

    public PlayerSettings withSpeed(float speed) {
        return new PlayerSettings(volume, muted, shuffle, repeat, speed, equalizer);
    }

    public PlayerSettings withEqualizer(EqualizerSettings equalizer) {
        return new PlayerSettings(volume, muted, shuffle, repeat, speed, equalizer);
    }

    public float effectiveVolume() {
        return muted ? 0f : volume;
    }
}
