package com.void2.simplemusicplayer.library;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class SquarePictureTest {
    @TempDir
    Path folder;

    @Test
    void averagesTheMiddleSquare() {
        BufferedImage wide = new BufferedImage(8, 4, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 4; y++) {
            // The outer columns are cut off; the inner ones are half black, half white, then transparent.
            for (int x = 0; x < 8; x++) wide.setRGB(x, y, x < 2 || x > 5 ? 0xFFFF0000 : x > 3 ? 0x00FF0000 : x == 2 ? 0xFF000000 : 0xFFFFFFFF);
        }
        BufferedImage small = SquarePicture.reduce(wide, 2);
        assertEquals(2, small.getWidth());
        assertEquals(2, small.getHeight());
        assertEquals(0xFF7F7F7F, small.getRGB(0, 0));
        assertEquals(0, small.getRGB(1, 1));
    }

    @Test
    void keepsSmallPixelArtAsItIs() throws IOException {
        BufferedImage icon = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        icon.setRGB(3, 5, 0x80123456);
        Path source = folder.resolve("icon.png");
        ImageIO.write(icon, "png", source.toFile());
        Path target = folder.resolve("icons/mine.png");
        SquarePicture.save(source, target, 96);
        BufferedImage saved = ImageIO.read(target.toFile());
        assertEquals(16, saved.getWidth());
        assertEquals(0x80123456, saved.getRGB(3, 5));
        assertEquals(0, saved.getRGB(0, 0));
    }

    @Test
    void acceptsOtherFormatsButNoOtherFiles() throws IOException {
        Path photo = folder.resolve("photo.jpg");
        ImageIO.write(new BufferedImage(300, 200, BufferedImage.TYPE_INT_RGB), "jpg", photo.toFile());
        SquarePicture.save(photo, folder.resolve("photo.png"), 48);
        assertEquals(48, ImageIO.read(folder.resolve("photo.png").toFile()).getHeight());

        Path text = Files.writeString(folder.resolve("text.png"), "hello");
        assertThrows(IOException.class, () -> SquarePicture.save(text, folder.resolve("out.png"), 48));
        assertFalse(Files.exists(folder.resolve("out.png")));
    }
}
