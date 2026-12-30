package com.void2.simplemusicplayer.client.gui.widget;

import com.void2.simplemusicplayer.client.gui.Theme;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.util.Mth;

import java.util.function.Consumer;

/** Picks a color: saturation and brightness in the square, hue in the bar to the right of it. */
public final class ColorField extends AbstractWidget {
    private static final int HUE_WIDTH = 12;
    private static final int HUE_SECTORS = 6;

    private enum Part { SQUARE, HUE }

    private final Consumer<Integer> onChange;
    /** Kept apart from the color, because gray has no hue and black has no saturation. */
    private float hue;
    private float saturation;
    private float brightness;
    private Part dragged;

    public ColorField(int x, int y, int width, int height, int color, Consumer<Integer> onChange) {
        super(x, y, width, height, Theme.translate("color"));
        this.onChange = onChange;
        setColor(color);
    }

    public void setColor(int color) {
        if ((color() ^ color) << 8 == 0) return;
        float red = (color >> 16 & 0xFF) / 255f;
        float green = (color >> 8 & 0xFF) / 255f;
        float blue = (color & 0xFF) / 255f;
        float max = Math.max(red, Math.max(green, blue));
        float range = max - Math.min(red, Math.min(green, blue));
        brightness = max;
        saturation = max == 0 ? 0 : range / max;
        if (range == 0) return;
        float sector = max == red ? (green - blue) / range : max == green ? 2 + (blue - red) / range : 4 + (red - green) / range;
        hue = Mth.positiveModulo(sector / HUE_SECTORS, 1f);
    }

    private int color() {
        return hsv(hue, saturation, brightness);
    }

    private static int hsv(float hue, float saturation, float brightness) {
        return 0xFF000000 | Mth.hsvToRgb(Math.min(hue, 0.9999f), saturation, brightness);
    }

    private int squareWidth() {
        return width - HUE_WIDTH - Theme.GAP;
    }

    @Override
    public void onClick(double mouseX, double mouseY) {
        dragged = mouseX < getX() + squareWidth() + Theme.GAP / 2.0 ? Part.SQUARE : Part.HUE;
        moveTo(mouseX, mouseY);
    }

    @Override
    protected void onDrag(double mouseX, double mouseY, double dragX, double dragY) {
        moveTo(mouseX, mouseY);
    }

    @Override
    public void onRelease(double mouseX, double mouseY) {
        dragged = null;
    }

    private void moveTo(double mouseX, double mouseY) {
        float down = (float) Math.clamp((mouseY - getY()) / (height - 1), 0, 1);
        if (dragged == Part.HUE) {
            hue = down;
        } else if (dragged == Part.SQUARE) {
            saturation = (float) Math.clamp((mouseX - getX()) / (squareWidth() - 1), 0, 1);
            brightness = 1 - down;
        }
        onChange.accept(color());
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int squareWidth = squareWidth();
        for (int column = 0; column < squareWidth; column++) {
            int x = getX() + column;
            graphics.fillGradient(x, getY(), x + 1, getBottom(), hsv(hue, column / (squareWidth - 1f), 1), 0xFF000000);
        }
        int hueX = getRight() - HUE_WIDTH;
        for (int sector = 0; sector < HUE_SECTORS; sector++) {
            graphics.fillGradient(hueX, getY() + sector * height / HUE_SECTORS, getRight(), getY() + (sector + 1) * height / HUE_SECTORS,
                    hsv(sector / (float) HUE_SECTORS, 1, 1), hsv((sector + 1f) / HUE_SECTORS, 1, 1));
        }
        graphics.renderOutline(getX() - 1, getY() - 1, squareWidth + 2, height + 2, Theme.controlBorder());
        graphics.renderOutline(hueX - 1, getY() - 1, HUE_WIDTH + 2, height + 2, Theme.controlBorder());

        int markX = getX() + Math.round(saturation * (squareWidth - 1));
        int markY = getY() + Math.round((1 - brightness) * (height - 1));
        graphics.renderOutline(markX - 3, markY - 3, 7, 7, 0xFF000000);
        graphics.renderOutline(markX - 2, markY - 2, 5, 5, 0xFFFFFFFF);
        int hueY = getY() + Math.round(hue * (height - 1));
        graphics.renderOutline(hueX - 2, hueY - 2, HUE_WIDTH + 4, 5, 0xFF000000);
        graphics.renderOutline(hueX - 1, hueY - 1, HUE_WIDTH + 2, 3, 0xFFFFFFFF);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
