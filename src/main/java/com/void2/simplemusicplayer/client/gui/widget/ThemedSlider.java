package com.void2.simplemusicplayer.client.gui.widget;

import com.void2.simplemusicplayer.client.gui.Theme;
import com.void2.simplemusicplayer.player.MusicPlayer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;

/** A thin horizontal line; its handle appears under the mouse. The value is written after it or in a tooltip. */
public final class ThemedSlider extends Slider {
    private static final int TRACK_HEIGHT = 2;
    private static final int HANDLE_WIDTH = 4;
    private static final int HANDLE_HEIGHT = 8;
    private static final double STEP = 0.05;

    private final Supplier<String> text;
    private final boolean textInTooltip;
    private final int barWidth;
    private String tooltipText = "";

    /** @param widestText the longest thing {@code text} can return, or empty to show the text in a tooltip */
    public ThemedSlider(int x, int y, int width, Component label, DoubleSupplier value, DoubleConsumer onChange,
                        Supplier<String> text, String widestText) {
        super(x, y, width, Theme.CONTROL_HEIGHT, label, value, onChange, true, STEP);
        this.text = text;
        this.textInTooltip = widestText.isEmpty();
        this.barWidth = textInTooltip ? width : width - 2 * Theme.GAP - Theme.font().width(widestText);
    }

    public static ThemedSlider volume(int x, int y, int width, MusicPlayer player) {
        return new ThemedSlider(x, y, width, Theme.translate("volume"),
                () -> player.settings().effectiveVolume(), value -> player.setVolume((float) value),
                () -> Math.round(player.settings().effectiveVolume() * 100) + "%", "");
    }

    @Override
    protected double valueAt(double mouseX, double mouseY) {
        return (mouseX - getX() - HANDLE_WIDTH / 2.0) / (barWidth - HANDLE_WIDTH);
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int trackY = getY() + (height - TRACK_HEIGHT) / 2;
        int handleX = getX() + (int) Math.round(shownValue() * (barWidth - HANDLE_WIDTH));
        // Without the handle the line itself has to reach both ends.
        int filledTo = isHot() ? handleX : getX() + (int) Math.round(shownValue() * barWidth);
        graphics.fill(getX(), trackY, getX() + barWidth, trackY + TRACK_HEIGHT, Theme.groove());
        graphics.fill(getX(), trackY, filledTo, trackY + TRACK_HEIGHT, Theme.accent());
        if (isHot()) {
            Theme.round(graphics, handleX, getY() + (height - HANDLE_HEIGHT) / 2, HANDLE_WIDTH, HANDLE_HEIGHT, Theme.text());
        }

        String shownText = text.get();
        if (!textInTooltip) {
            Theme.text(graphics, shownText, getRight() - Theme.font().width(shownText), Theme.centerText(getY(), height), width, Theme.textMuted());
        } else if (!shownText.equals(tooltipText)) {
            tooltipText = shownText;
            setTooltip(Tooltip.create(Component.empty().append(getMessage()).append(": " + shownText)));
        }
    }
}
