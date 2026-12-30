package com.void2.simplemusicplayer.client.gui.widget;

import com.void2.simplemusicplayer.client.gui.Theme;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;

import java.util.function.IntSupplier;

/** A sample of a color; a click lets the user choose another one. */
public final class ColorButton extends AbstractButton {
    private final IntSupplier color;
    private final Runnable action;

    public ColorButton(int x, int y, IntSupplier color, Runnable action) {
        super(x, y, Theme.CONTROL_HEIGHT, Theme.CONTROL_HEIGHT, Theme.translate("color.pick"));
        this.color = color;
        this.action = action;
        setTooltip(Tooltip.create(getMessage()));
    }

    @Override
    public void onPress() {
        action.run();
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        Theme.box(graphics, getX(), getY(), width, height, color.getAsInt(), Theme.isHot(this) ? Theme.text() : Theme.controlBorder());
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
