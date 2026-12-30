package com.void2.simplemusicplayer.platform;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** Text input of the game with a frame of the mod. */
public abstract class BaseTextField extends EditBox {
    private static final int TEXT_HEIGHT = 8;
    private static final int TICK_MILLIS = 50;

    private final int inset;
    private long nextBlinkTick;

    /** @param inset distance from the text to the left and the right edge */
    protected BaseTextField(int x, int y, int width, int height, int inset, Component label) {
        super(Minecraft.getInstance().font, x, y, width, height, label);
        this.inset = inset;
        setBordered(false);
    }

    /** Draws everything below the text. */
    protected abstract void drawFrame(Canvas canvas);

    /** Called before the field itself uses the key. Returns true if it must not do that. */
    protected abstract boolean pressKey(int keyCode);

    public final int getRight() {
        return getX() + width;
    }

    public final int getBottom() {
        return getY() + height;
    }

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
        blink();
        super.renderWidget(new WithoutShadow(graphics), mouseX, mouseY, partialTick);
        graphics.pose().popPose();
    }

    /** The cursor counts ticks, which only screens get. */
    private void blink() {
        long now = Platform.millis();
        if (now < nextBlinkTick) return;
        nextBlinkTick = now + TICK_MILLIS;
        tick();
    }

    /** The field has no setting for the shadow of its text. */
    private static final class WithoutShadow extends GuiGraphics {
        WithoutShadow(GuiGraphics graphics) {
            super(Minecraft.getInstance(), graphics.bufferSource());
            pose().last().pose().set(graphics.pose().last().pose());
            pose().last().normal().set(graphics.pose().last().normal());
        }

        @Override
        public int drawString(Font font, String text, int x, int y, int color, boolean shadow) {
            return super.drawString(font, text, x, y, color, false);
        }

        @Override
        public int drawString(Font font, FormattedCharSequence text, int x, int y, int color, boolean shadow) {
            return super.drawString(font, text, x, y, color, false);
        }
    }
}
