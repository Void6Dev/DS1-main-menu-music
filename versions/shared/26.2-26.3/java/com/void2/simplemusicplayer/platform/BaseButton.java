package com.void2.simplemusicplayer.platform;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;

/** Hides the differences between the versions of Minecraft from the buttons of the mod. */
public abstract class BaseButton extends AbstractButton {
    protected BaseButton(int x, int y, int width, int height, Component label) {
        super(x, y, width, height, label);
    }

    protected abstract void draw(Canvas canvas, int mouseX, int mouseY);

    /** Called for a click and for Enter or Space. */
    protected abstract void press();

    @Override
    protected final void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        draw(new Canvas(graphics), mouseX, mouseY);
    }

    @Override
    public final void onPress(InputWithModifiers input) {
        press();
    }
}
