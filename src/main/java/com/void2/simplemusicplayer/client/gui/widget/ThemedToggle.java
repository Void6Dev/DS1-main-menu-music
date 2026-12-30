package com.void2.simplemusicplayer.client.gui.widget;

import com.void2.simplemusicplayer.client.gui.Theme;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** A labelled on/off switch as wide as its row. */
public final class ThemedToggle extends AbstractButton {
    private static final int SWITCH_WIDTH = 18;
    private static final int SWITCH_HEIGHT = 10;
    private static final int KNOB_SIZE = SWITCH_HEIGHT - 4;

    private final BooleanSupplier value;
    private final Consumer<Boolean> onChange;

    public ThemedToggle(int x, int y, int width, Component label, Component tooltip, BooleanSupplier value, Consumer<Boolean> onChange) {
        super(x, y, width, Theme.CONTROL_HEIGHT, label);
        this.value = value;
        this.onChange = onChange;
        setTooltip(Tooltip.create(tooltip));
    }

    @Override
    public void onPress() {
        onChange.accept(!value.getAsBoolean());
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        boolean on = value.getAsBoolean();
        if (Theme.isHot(this)) Theme.round(graphics, getX(), getY(), width, height, Theme.control());

        int switchX = getRight() - Theme.GAP - SWITCH_WIDTH;
        int switchY = getY() + (height - SWITCH_HEIGHT) / 2;
        Theme.round(graphics, switchX, switchY, SWITCH_WIDTH, SWITCH_HEIGHT, on ? Theme.accent() : Theme.groove());
        int knobX = on ? switchX + SWITCH_WIDTH - 2 - KNOB_SIZE : switchX + 2;
        Theme.round(graphics, knobX, switchY + 2, KNOB_SIZE, KNOB_SIZE, on ? Theme.onAccent() : Theme.textMuted());

        Theme.text(graphics, getMessage(), getX() + Theme.GAP, Theme.centerText(getY(), height),
                switchX - getX() - 2 * Theme.GAP, Theme.text());
    }

    @Override
    protected MutableComponent createNarrationMessage() {
        return CommonComponents.optionStatus(getMessage(), value.getAsBoolean());
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
