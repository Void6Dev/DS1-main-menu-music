package com.void2.simplemusicplayer.platform;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.util.FormattedCharSequence;

/** Draws on the screen. The game has changed how this works in nearly every version, so the mod only draws with this. */
public final class Canvas {
    final GuiGraphicsExtractor graphics;

    Canvas(GuiGraphicsExtractor graphics) {
        this.graphics = graphics;
    }

    /** Size of the screen in the pixels of the interface. */
    public int width() {
        return graphics.guiWidth();
    }

    public int height() {
        return graphics.guiHeight();
    }

    public void fill(int left, int top, int right, int bottom, int color) {
        graphics.fill(left, top, right, bottom, color);
    }

    /** From top to bottom. */
    public void gradient(int left, int top, int right, int bottom, int topColor, int bottomColor) {
        graphics.fillGradient(left, top, right, bottom, topColor, bottomColor);
    }

    public void gradientToRight(int left, int top, int right, int bottom, int leftColor, int rightColor) {
        // The game only draws gradients from top to bottom, so this one is turned.
        graphics.pose().pushMatrix();
        graphics.pose().translate(left, bottom);
        graphics.pose().rotate((float) Math.toRadians(-90));
        graphics.fillGradient(0, 0, bottom - top, right - left, leftColor, rightColor);
        graphics.pose().popMatrix();
    }

    public void text(String text, int x, int y, int color) {
        graphics.text(font(), text, x, y, color, false);
    }

    public void text(FormattedCharSequence text, int x, int y, int color) {
        graphics.text(font(), text, x, y, color, false);
    }

    private static Font font() {
        return Minecraft.getInstance().font;
    }

    /** Draws a square sprite, multiplied by a color. */
    public void sprite(Texture sprite, int x, int y, int size, int color) {
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite.id, x, y, size, size, color);
    }

    /**
     * Draws a part of an uploaded square picture.
     *
     * @param x    where the whole picture would be
     * @param size side of the whole picture on the screen
     */
    public void partOf(Texture picture, int x, int y, int size, int partX, int partY, int partWidth, int partHeight) {
        graphics.blit(RenderPipelines.GUI_TEXTURED, picture.id, x + partX, y + partY, partX, partY, partWidth, partHeight, size, size);
    }

    /** Until {@link #disableScissor()} nothing outside of the rectangle is drawn. */
    public void enableScissor(int left, int top, int right, int bottom) {
        graphics.enableScissor(left, top, right, bottom);
    }

    public void disableScissor() {
        graphics.disableScissor();
    }

    /** Draws over what was drawn before, also over its text and pictures. */
    public void above(Runnable drawing) {
        graphics.nextStratum();
        drawing.run();
        graphics.nextStratum();
    }

    /** Draws over everything else. */
    public void onTop(Runnable drawing) {
        above(drawing);
    }
}
