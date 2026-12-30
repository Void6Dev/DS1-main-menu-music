package com.void2.simplemusicplayer.player;

import com.void2.simplemusicplayer.audio.EqualizerPreset;
import com.void2.simplemusicplayer.audio.EqualizerSettings;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class PlayerStateTest {
    @TempDir
    Path folder;

    @Test
    void survivesARestart() throws IOException {
        EqualizerSettings equalizer = EqualizerSettings.DEFAULT.withPreset(EqualizerPreset.ROCK).withPreamp(-3f);
        PlayerState state = new PlayerState(new PlayerSettings(0.3f, true, true, RepeatMode.ONE, 1.25f, equalizer), "C:\\Музыка\\a=b.ogg", 0.42);
        Path file = folder.resolve("sub/state.properties");
        state.write(file);
        assertEquals(state, PlayerState.read(file));
    }

    @Test
    void readsTheFileOfTheFirstVersion() throws IOException {
        Path file = Files.writeString(folder.resolve("state.properties"),
                "volume=0.5\nmuted=false\nshuffle=true\nrepeatMode=1\nspeed=1.0\nlastTrack=/music/a.ogg\nlastPosition=0.25\n");
        assertEquals(new PlayerState(PlayerSettings.DEFAULT.withVolume(0.5f).withShuffle(true).withRepeat(RepeatMode.ALL), "/music/a.ogg", 0.25),
                PlayerState.read(file));
    }

    @Test
    void ignoresNonsense() throws IOException {
        Path file = Files.writeString(folder.resolve("state.properties"),
                "volume=NaN\nmuted=maybe\nrepeatMode=7\nspeed=-4\nequalizerGains=1,x\nlastPosition=\\u00zz");
        assertEquals(PlayerSettings.DEFAULT, PlayerState.read(file).settings());
        Files.writeString(file, "volume=7\nspeed=100\nequalizerGains=99,-99");
        PlayerSettings settings = PlayerState.read(file).settings();
        assertEquals(1f, settings.volume());
        assertEquals(PlayerSettings.MAX_SPEED, settings.speed());
        assertEquals(12f, settings.equalizer().gains().get(0));
        assertEquals(-12f, settings.equalizer().gains().get(1));
        assertEquals(PlayerSettings.DEFAULT, PlayerState.read(folder.resolve("missing")).settings());
    }
}
