package com.void2.simplemusicplayer.library;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;

/** Makes covers and playlist icons out of pictures of any size: the middle square, reduced to a few pixels. */
public final class SquarePicture {
    private static final long MAX_PIXELS = 50_000_000;

    private SquarePicture() {}

    /**
     * Reads PNG, JPEG, GIF or BMP and writes PNG. A smaller picture keeps its size.
     *
     * @param maxSize longest side of the result in pixels
     */
    public static void save(Path source, Path target, int maxSize) throws IOException {
        try (ImageInputStream input = ImageIO.createImageInputStream(source.toFile())) {
            save(input, target, maxSize);
        }
    }

    /** The same for a picture that is not in a file of its own. */
    public static void save(byte[] source, Path target, int maxSize) throws IOException {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(source))) {
            save(input, target, maxSize);
        }
    }

    private static void save(ImageInputStream source, Path target, int maxSize) throws IOException {
        BufferedImage picture = reduce(read(source), maxSize);
        Files.createDirectories(target.getParent());
        if (!ImageIO.write(picture, "png", target.toFile())) throw new IOException("Unable to write PNG");
    }

    /** @param input null if the source could not be opened */
    private static BufferedImage read(ImageInputStream input) throws IOException {
        Iterator<ImageReader> readers = input == null ? null : ImageIO.getImageReaders(input);
        if (readers == null || !readers.hasNext()) throw new IOException("Not a picture");
        ImageReader reader = readers.next();
        try {
            reader.setInput(input);
            // A small file may unpack into gigabytes.
            if ((long) reader.getWidth(0) * reader.getHeight(0) > MAX_PIXELS) throw new IOException("The picture is too large");
            return reader.read(0);
        } finally {
            reader.dispose();
        }
    }

    /** Every pixel of the result is the average of the pixels it stands for. */
    static BufferedImage reduce(BufferedImage source, int maxSize) {
        int side = Math.min(source.getWidth(), source.getHeight());
        int size = Math.min(side, maxSize);
        int left = (source.getWidth() - side) / 2;
        int top = (source.getHeight() - side) / 2;
        BufferedImage result = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                result.setRGB(x, y, average(source, left + x * side / size, top + y * side / size,
                        left + (x + 1) * side / size, top + (y + 1) * side / size));
            }
        }
        return result;
    }

    private static int average(BufferedImage source, int left, int top, int right, int bottom) {
        long alpha = 0;
        long red = 0;
        long green = 0;
        long blue = 0;
        for (int y = top; y < bottom; y++) {
            for (int x = left; x < right; x++) {
                int pixel = source.getRGB(x, y);
                int opacity = pixel >>> 24;
                // The color of transparent pixels must not shine through.
                alpha += opacity;
                red += (long) (pixel >> 16 & 0xFF) * opacity;
                green += (long) (pixel >> 8 & 0xFF) * opacity;
                blue += (long) (pixel & 0xFF) * opacity;
            }
        }
        if (alpha == 0) return 0;
        int count = (right - left) * (bottom - top);
        return (int) (alpha / count) << 24 | (int) (red / alpha) << 16 | (int) (green / alpha) << 8 | (int) (blue / alpha);
    }
}
