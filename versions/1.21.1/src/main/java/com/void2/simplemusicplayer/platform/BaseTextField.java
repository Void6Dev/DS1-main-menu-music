package com.void2.simplemusicplayer.platform;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/** Text input of the game with a frame of the mod. */
public abstract class BaseTextField extends EditBox {
    private static final int TEXT_HEIGHT = 8;

    private final int inset;

    /** @param inset distance from the text to the left and the right edge */
    protected BaseTextField(int x, int y, int width, int height, int inset, Component label) {
        super(Minecraft.getInstance().font, x, y, width, height, label);
        this.inset = inset;
        setBordered(false);
        setTextShadow(false);
    }

    /** Draws everything below the text. */
    protected abstract void drawFrame(Canvas canvas);

    /** Called before the field itself uses the key. Returns true if it must not do that. */
    protected abstract boolean pressKey(int keyCode);

    @Override
    public final int getInnerWidth() {
        return width - 2 * inset;
    }

    @Override
    public final void onClick(double mouseX, double mouseY) {
        super.onClick(mouseX - inset, mouseY);
    }

    @Override
    public final boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        return canConsumeInput() && pressKey(keyCode) || super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public final void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        drawFrame(new Canvas(graphics));
        // Without the vanilla frame the text would stick to the corner.
        graphics.pose().pushPose();
        graphics.pose().translate(inset, (height - TEXT_HEIGHT) / 2f, 0);
        super.renderWidget(graphics, mouseX, mouseY, partialTick);
        graphics.pose().popPose();
    }
}
