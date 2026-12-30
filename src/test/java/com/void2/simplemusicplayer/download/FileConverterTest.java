package com.void2.simplemusicplayer.download;

import com.void2.simplemusicplayer.Await;
import com.void2.simplemusicplayer.download.DownloadStatus.Phase;
import com.void2.simplemusicplayer.library.GameMusic;
import com.void2.simplemusicplayer.library.MusicPaths;
import com.void2.simplemusicplayer.library.TrackLibrary;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@DisabledOnOs(OS.WINDOWS)
class FileConverterTest {
    @TempDir
    Path folder;

    @Test
    void convertsEveryFileOnce() throws IOException {
        // Copies the file after "-i" to the last argument and fails on damaged ones. Every cover is the same.
        ImageIO.write(new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB), "png", folder.resolve("ffmpeg.picture").toFile());
        Path ffmpeg = Files.writeString(folder.resolve("ffmpeg"), """
                #!/bin/sh
                while [ "$1" != "-i" ]; do shift; done
                source=$2
                for target; do :; done
                grep -q damaged "$source" && { echo half > "$target"; exit 1; }
                case "$target" in *.png) source="$0.picture"; esac
                cp "$source" "$target"
                """);
        assertTrue(ffmpeg.toFile().setExecutable(true));
        Path good = Files.writeString(folder.resolve("good song.flac"), "music");
        Path damaged = Files.writeString(folder.resolve("bad.m4a"), "damaged");
        List<Path> files = List.of(damaged, good);
        AtomicInteger converted = new AtomicInteger();
        MusicPaths paths = new MusicPaths(folder);
        TrackLibrary library = new TrackLibrary(paths, new GameMusic(folder.resolve("assets"), "17"), Runnable::run, Runnable::run);
        library.onChanged(converted::incrementAndGet);

        try (FileConverter converter = new FileConverter(new ToolManager(folder.resolve("tools"), tool -> ffmpeg.toString()), library)) {
            assertFalse(converter.needsInstallation());
            assertEquals(files, converter.pending(files));
            converter.start(files);
            assertTrue(converter.pending(files).isEmpty());
            Await.until("it is done", () -> converter.status().phase() == Phase.DONE);
        }
        assertEquals(1, converted.get());
        assertEquals("good song.ogg", library.tracks().getFirst().key());
        assertTrue(Files.exists(library.tracks().getFirst().cover()), "the cover is kept as well");
        assertFalse(Files.exists(paths.coverFile("bad.ogg")));
        assertEquals("music", Files.readString(folder.resolve("good song.ogg")));
        assertTrue(Files.exists(good), "the original stays");
        assertFalse(Files.exists(folder.resolve("bad.ogg")));
        assertFalse(Files.exists(folder.resolve("bad.ogg.part")));
    }
}
