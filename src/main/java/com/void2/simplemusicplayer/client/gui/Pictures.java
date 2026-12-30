package com.void2.simplemusicplayer.client.gui;

import com.mojang.blaze3d.platform.NativeImage;
import com.void2.simplemusicplayer.SimpleMusicPlayer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.IntSupplier;

/**
 * Square textures made of PNG files: covers and playlist icons. They are loaded in the background when first drawn and
 * made as small as the user wants: a cover should look like a part of Minecraft.
 */
public final class Pictures {
    private static final Logger LOGGER = LoggerFactory.getLogger(Pictures.class);
    /** Larger ones would not look better at the size the player shows them. */
    public static final int MAX_SIZE = 96;
    private static final int CAPACITY = 256;
    private static final long MAX_FILE_BYTES = 16L << 20;

    private static final class Picture {
        ResourceLocation texture;
        int color;
    }

    private record Loaded(NativeImage image, int color) {}

    /** Creates the file of a picture that is missing, if it can. Called in the background. */
    @FunctionalInterface
    public interface Source {
        void create(Path file) throws IOException;
    }

    /** The same file is loaded again after the user has chosen another size. */
    private record Key(Path file, int size) {}

    /** Common to covers and icons: a texture with the name of another one would replace it. */
    private static int nextId;

    private final Minecraft minecraft;
    private final Executor background;
    private final IntSupplier wantedSize;
    private final Source source;
    private final Map<Key, Picture> pictures = new LinkedHashMap<>(16, 0.75f, true);

    /** @param wantedSize side of the pictures in pixels, 0 for as large as useful */
    public Pictures(Minecraft minecraft, Executor background, IntSupplier wantedSize, Source source) {
        this.source = source;
        this.minecraft = minecraft;
        this.background = background;
        this.wantedSize = wantedSize;
    }

    /**
     * Draws a picture without its corner pixels, like everything else in the mod.
     *
     * @return false if the picture is not loaded yet or cannot be loaded; nothing is drawn then
     */
    public boolean draw(GuiGraphics graphics, Path file, int x, int y, int size) {
        Picture picture = find(file);
        if (picture == null) return false;
        graphics.blit(picture.texture, x + 1, y, 0, 1, 0, size - 2, 1, size, size);
        graphics.blit(picture.texture, x, y + 1, 0, 0, 1, size, size - 2, size, size);
        graphics.blit(picture.texture, x + 1, y + size - 1, 0, 1, size - 1, size - 2, 1, size, size);
        return true;
    }

    /** The color that stands out in a picture, or {@code fallback} if there is no picture. */
    public int colorOf(Path file, int fallback) {
        Picture picture = find(file);
        return picture == null ? fallback : picture.color;
    }

    /** Null if the picture cannot be drawn, at least not yet. */
    private Picture find(Path file) {
        Key key = new Key(file, wantedSize.getAsInt());
        Picture picture = pictures.get(key);
        if (picture == null) load(key);
        return picture == null || picture.texture == null ? null : picture;
    }

    private void load(Key key) {
        Picture picture = new Picture();
        pictures.put(key, picture);
        dropOldest();
        CompletableFuture.supplyAsync(() -> read(key.file, key.size), background).thenAcceptAsync(loaded -> {
            if (loaded == null) return;
            if (pictures.get(key) != picture) {
                loaded.image.close();
                return;
            }
            picture.color = loaded.color;
            picture.texture = SimpleMusicPlayer.id("picture/" + nextId++);
            minecraft.getTextureManager().register(picture.texture, new DynamicTexture(loaded.image));
        }, minecraft);
    }

    private void dropOldest() {
        if (pictures.size() <= CAPACITY) return;
        var oldest = pictures.entrySet().iterator();
        ResourceLocation texture = oldest.next().getValue().texture;
        oldest.remove();
        if (texture != null) minecraft.getTextureManager().release(texture);
    }

    private Loaded read(Path file, int wantedSize) {
        try {
            if (!Files.exists(file)) source.create(file);
            if (!Files.isRegularFile(file) || Files.size(file) > MAX_FILE_BYTES) return null;
            try (InputStream stream = Files.newInputStream(file); NativeImage full = NativeImage.read(stream)) {
                int side = Math.min(full.getWidth(), full.getHeight());
                int size = Math.min(side, wantedSize == 0 ? MAX_SIZE : Math.min(wantedSize, MAX_SIZE));
                NativeImage square = new NativeImage(size, size, false);
                full.resizeSubRectTo((full.getWidth() - side) / 2, (full.getHeight() - side) / 2, side, side, square);
                return new Loaded(square, mainColor(square));
            }
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Unable to read picture {}: {}", file, e.toString());
            return null;
        }
    }

    /** Average of the pixels; colorful ones count more, so a bright detail wins over a gray background. */
    private static int mainColor(NativeImage image) {
        long red = 0;
        long green = 0;
        long blue = 0;
        long total = 0;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int pixel = image.getPixelRGBA(x, y);
                int r = FastColor.ABGR32.red(pixel);
                int g = FastColor.ABGR32.green(pixel);
                int b = FastColor.ABGR32.blue(pixel);
                int weight = 1 + Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
                red += (long) r * weight;
                green += (long) g * weight;
                blue += (long) b * weight;
                total += weight;
            }
        }
        return FastColor.ARGB32.color((int) (red / total), (int) (green / total), (int) (blue / total));
    }
}
