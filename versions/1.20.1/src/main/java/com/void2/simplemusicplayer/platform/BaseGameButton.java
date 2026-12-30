package com.void2.simplemusicplayer.platform;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/** A button with the background of Minecraft and a picture instead of the label. */
public abstract class BaseGameButton extends Button {
    protected BaseGameButton(int x, int y, int width, int height, Component label, Runnable action) {
        super(x, y, width, height, label, button -> action.run(), DEFAULT_NARRATION);
    }

    /** Draws over the background. */
    protected abstract void drawPicture(Canvas canvas);

    @Override
    protected final void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderWidget(graphics, mouseX, mouseY, partialTick);
        drawPicture(new Canvas(graphics));
    }

    /** The label is only for the tooltip and the narrator. */
    @Override
    public final void renderString(GuiGraphics graphics, Font font, int color) {}
}
