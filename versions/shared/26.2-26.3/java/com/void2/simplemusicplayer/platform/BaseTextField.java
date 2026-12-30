package com.void2.simplemusicplayer.platform;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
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
    public final void onClick(MouseButtonEvent event, boolean doubleClick) {
        super.onClick(withoutInset(event), doubleClick);
    }

    @Override
    protected final void onDrag(MouseButtonEvent event, double dragX, double dragY) {
        super.onDrag(withoutInset(event), dragX, dragY);
    }

    private MouseButtonEvent withoutInset(MouseButtonEvent event) {
        return new MouseButtonEvent(event.x() - inset, event.y(), event.buttonInfo());
    }

    /** Only the text itself has a setting for the shadow. */
    @Override
    public final void setHint(Component hint) {
        super.setHint(hint.copy().withStyle(style -> style.withShadowColor(0)));
    }

    @Override
    public final boolean keyPressed(KeyEvent event) {
        return canConsumeInput() && pressKey(event.key()) || super.keyPressed(event);
    }

    @Override
    public final void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        drawFrame(new Canvas(graphics));
        // Without the vanilla frame the text would stick to the corner.
        graphics.pose().pushMatrix();
        graphics.pose().translate(inset, (height - TEXT_HEIGHT) / 2f);
        super.extractWidgetRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.pose().popMatrix();
    }
}
