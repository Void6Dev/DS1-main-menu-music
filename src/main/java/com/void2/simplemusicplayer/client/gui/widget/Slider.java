package com.void2.simplemusicplayer.client.gui.widget;

import com.mojang.blaze3d.platform.InputConstants;
import com.void2.simplemusicplayer.client.gui.Theme;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;

import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;

/** Behavior of everything that is dragged to a value from 0 to 1. Subclasses decide how it looks. */
abstract class Slider extends AbstractWidget {
    private final DoubleSupplier value;
    private final DoubleConsumer onChange;
    private final boolean live;
    private final double step;
    private boolean dragging;
    private double dragValue;

    /**
     * @param live report every movement of the handle; otherwise only its final place
     * @param step change for one turn of the mouse wheel or one key press
     */
    Slider(int x, int y, int width, int height, Component label, DoubleSupplier value, DoubleConsumer onChange, boolean live, double step) {
        super(x, y, width, height, label);
        this.value = value;
        this.onChange = onChange;
        this.live = live;
        this.step = step;
    }

    /** Value at a place of the widget; may be out of range. */
    protected abstract double valueAt(double mouseX, double mouseY);

    /** The displayed value; while the handle is held this is where it is, not what it controls. */
    protected final double shownValue() {
        return Math.clamp(dragging ? dragValue : value.getAsDouble(), 0, 1);
    }

    protected final boolean isDragged() {
        return dragging;
    }

    /** True if the widget should look like it reacts to the user. */
    protected final boolean isHot() {
        return active && dragging || Theme.isHot(this);
    }

    @Override
    public void onClick(double mouseX, double mouseY) {
        dragging = true;
        moveTo(mouseX, mouseY);
    }

    @Override
    protected void onDrag(double mouseX, double mouseY, double dragX, double dragY) {
        if (dragging) moveTo(mouseX, mouseY);
    }

    @Override
    public void onRelease(double mouseX, double mouseY) {
        if (dragging && !live) onChange.accept(dragValue);
        dragging = false;
    }

    private void moveTo(double mouseX, double mouseY) {
        dragValue = Math.clamp(valueAt(mouseX, mouseY), 0, 1);
        if (live) onChange.accept(dragValue);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!active || !isMouseOver(mouseX, mouseY)) return false;
        change(Math.signum(scrollY));
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (!active || modifiers != 0) return false;
        switch (keyCode) {
            case InputConstants.KEY_LEFT, InputConstants.KEY_DOWN -> change(-1);
            case InputConstants.KEY_RIGHT, InputConstants.KEY_UP -> change(1);
            default -> {
                return false;
            }
        }
        return true;
    }

    private void change(double steps) {
        onChange.accept(Math.clamp(value.getAsDouble() + steps * step, 0, 1));
    }

    @Override
    public void playDownSound(SoundManager sounds) {
        // A click over the music on every seek would be noise.
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
