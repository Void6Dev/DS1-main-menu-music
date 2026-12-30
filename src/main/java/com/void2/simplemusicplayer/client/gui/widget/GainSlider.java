package com.void2.simplemusicplayer.client.gui.widget;

import com.void2.simplemusicplayer.audio.EqualizerSettings;
import com.void2.simplemusicplayer.client.gui.Theme;
import com.void2.simplemusicplayer.platform.Canvas;
import net.minecraft.network.chat.Component;

import java.util.function.BooleanSupplier;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;

/** A vertical slider of the equalizer: the gain in dB above, the frequency below, zero in the middle. */
public final class GainSlider extends Slider {
    private static final int TEXT_ROW = 11;
    private static final int TRACK_WIDTH = 2;
    private static final int HANDLE_WIDTH = 10;
    private static final int HANDLE_HEIGHT = 4;
    private static final float RANGE = 2 * EqualizerSettings.MAX_GAIN;
    /** Close to the middle the handle sticks to zero. */
    private static final double SNAP = 0.75;

    private final DoubleSupplier gain;
    private final BooleanSupplier enabled;

    /** @param enabled false draws the slider pale; it still can be moved */
    public GainSlider(int x, int y, int width, int height, Component label, DoubleSupplier gain, DoubleConsumer onChange, BooleanSupplier enabled) {
        super(x, y, width, height, label, () -> gain.getAsDouble() / RANGE + 0.5,
                value -> onChange.accept(round((value - 0.5) * RANGE)), true, 1 / RANGE);
        this.gain = gain;
        this.enabled = enabled;
    }

    private static double round(double decibels) {
        return Math.abs(decibels) < SNAP ? 0 : Math.round(decibels * 2) / 2.0;
    }

    private int trackTop() {
        return getY() + TEXT_ROW;
    }

    private int trackHeight() {
        return height - 2 * TEXT_ROW;
    }

    @Override
    protected double valueAt(double mouseX, double mouseY) {
        return 1 - (mouseY - trackTop() - HANDLE_HEIGHT / 2.0) / (trackHeight() - HANDLE_HEIGHT);
    }

    @Override
    protected void draw(Canvas canvas, int mouseX, int mouseY) {
        int center = getX() + width / 2;
        int range = trackHeight() - HANDLE_HEIGHT;
        int handleY = trackTop() + (int) Math.round((1 - shownValue()) * range);
        int zeroY = trackTop() + trackHeight() / 2;
        int color = enabled.getAsBoolean() ? Theme.accent() : Theme.textDisabled();

        canvas.fill(center - HANDLE_WIDTH / 2, zeroY, center + HANDLE_WIDTH / 2, zeroY + 1, Theme.groove());
        canvas.fill(center - TRACK_WIDTH / 2, trackTop(), center + TRACK_WIDTH / 2, trackTop() + trackHeight(), Theme.groove());
        int handleCenter = handleY + HANDLE_HEIGHT / 2;
        canvas.fill(center - TRACK_WIDTH / 2, Math.min(handleCenter, zeroY), center + TRACK_WIDTH / 2, Math.max(handleCenter, zeroY), color);
        Theme.round(canvas, center - HANDLE_WIDTH / 2, handleY, HANDLE_WIDTH, HANDLE_HEIGHT,
                isHot() ? Theme.accent() : enabled.getAsBoolean() ? Theme.text() : Theme.textMuted());

        double shownGain = gain.getAsDouble();
        String gainText = shownGain == Math.rint(shownGain) ? "%+.0f".formatted(shownGain) : "%+.1f".formatted(shownGain);
        Theme.centeredText(canvas, shownGain == 0 ? "0" : gainText, center, getY(), width, isHot() ? Theme.accent() : Theme.textMuted());
        Theme.centeredText(canvas, getMessage().getString(), center, getBottom() - Theme.TEXT_HEIGHT, width, Theme.textMuted());
    }
}
