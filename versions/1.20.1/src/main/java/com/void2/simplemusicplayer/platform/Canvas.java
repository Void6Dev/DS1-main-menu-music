package com.void2.simplemusicplayer.platform;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.FormattedCharSequence;

/** Draws on the screen. The game has changed how this works in nearly every version, so the mod only draws with this. */
public final class Canvas {
    /** Above everything a screen of the game draws, its tooltips included. */
    private static final float TOP = 500;

    final GuiGraphics graphics;

    Canvas(GuiGraphics graphics) {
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
        graphics.pose().pushPose();
        graphics.pose().translate(left, bottom, 0);
        graphics.pose().mulPose(Axis.ZP.rotationDegrees(-90));
        graphics.fillGradient(0, 0, bottom - top, right - left, leftColor, rightColor);
        graphics.pose().popPose();
    }

    public void text(String text, int x, int y, int color) {
        graphics.drawString(font(), text, x, y, color, false);
    }

    public void text(FormattedCharSequence text, int x, int y, int color) {
        graphics.drawString(font(), text, x, y, color, false);
    }

    private static Font font() {
        return Minecraft.getInstance().font;
    }

    /** Draws a square sprite, multiplied by a color. */
    public void sprite(Texture sprite, int x, int y, int size, int color) {
        RenderSystem.enableBlend();
        graphics.setColor((color >> 16 & 0xFF) / 255f, (color >> 8 & 0xFF) / 255f, (color & 0xFF) / 255f, (color >>> 24) / 255f);
        graphics.blit(sprite.id, x, y, 0, 0f, 0f, size, size, size, size);
        graphics.setColor(1f, 1f, 1f, 1f);
    }

    /**
     * Draws a part of an uploaded square picture.
     *
     * @param x    where the whole picture would be
     * @param size side of the whole picture on the screen
     */
    public void partOf(Texture picture, int x, int y, int size, int partX, int partY, int partWidth, int partHeight) {
        graphics.blit(picture.id, x + partX, y + partY, 0, partX, partY, partWidth, partHeight, size, size);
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
        raise(10, drawing);
    }

    /** Draws over everything else. */
    public void onTop(Runnable drawing) {
        raise(TOP, drawing);
    }

    private void raise(float distance, Runnable drawing) {
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, distance);
        drawing.run();
        graphics.pose().popPose();
    }
}
