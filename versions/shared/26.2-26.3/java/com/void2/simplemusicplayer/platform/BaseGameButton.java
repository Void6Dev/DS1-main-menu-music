package com.void2.simplemusicplayer.platform;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/** A button with the background of Minecraft and a picture; the label is only for the tooltip and the narrator. */
public abstract class BaseGameButton extends Button {
    protected BaseGameButton(int x, int y, int width, int height, Component label, Runnable action) {
        super(x, y, width, height, label, button -> action.run(), DEFAULT_NARRATION);
    }

    /** Draws over the background. */
    protected abstract void drawPicture(Canvas canvas);

    @Override
    protected final void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        extractDefaultSprite(graphics);
        drawPicture(new Canvas(graphics));
    }
}
