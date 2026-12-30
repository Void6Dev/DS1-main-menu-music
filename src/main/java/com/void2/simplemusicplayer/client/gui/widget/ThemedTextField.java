package com.void2.simplemusicplayer.client.gui.widget;

import com.mojang.blaze3d.platform.InputConstants;
import com.void2.simplemusicplayer.client.gui.Theme;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/** Vanilla text input in the frame of the theme. */
public final class ThemedTextField extends EditBox {
    private static final int TEXT_INSET = 5;

    private final Runnable onSubmit;

    /** @param onSubmit called when Enter is pressed */
    public ThemedTextField(int x, int y, int width, Component hint, int maxLength, Runnable onSubmit) {
        super(Theme.font(), x, y, width, Theme.CONTROL_HEIGHT, hint);
        this.onSubmit = onSubmit;
        setBordered(false);
        setTextShadow(false);
        setTextColor(Theme.text());
        setMaxLength(maxLength);
        setHint(Component.literal(Theme.fit(hint.getString(), getInnerWidth())).withColor(Theme.textMuted()));
    }

    @Override
    public int getInnerWidth() {
        return width - 2 * TEXT_INSET;
    }

    @Override
    public void onClick(double mouseX, double mouseY) {
        super.onClick(mouseX - TEXT_INSET, mouseY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (canConsumeInput() && (keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER)) {
            onSubmit.run();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (isFocused()) Theme.box(graphics, getX(), getY(), width, height, Theme.control(), Theme.accent());
        else Theme.round(graphics, getX(), getY(), width, height, isHovered() ? Theme.controlHover() : Theme.control());
        // Without the vanilla frame the text would stick to the corner.
        graphics.pose().pushPose();
        graphics.pose().translate(TEXT_INSET, Theme.centerText(0, height), 0);
        super.renderWidget(graphics, mouseX, mouseY, partialTick);
        graphics.pose().popPose();
    }
}
