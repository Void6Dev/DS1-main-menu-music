package com.void2.simplemusicplayer.client.gui.widget;

import com.mojang.blaze3d.platform.InputConstants;
import com.void2.simplemusicplayer.client.gui.Theme;
import com.void2.simplemusicplayer.platform.BaseTextField;
import com.void2.simplemusicplayer.platform.Canvas;
import net.minecraft.network.chat.Component;

/** Vanilla text input in the frame of the theme. */
public final class ThemedTextField extends BaseTextField {
    private static final int TEXT_INSET = 5;

    private final Runnable onSubmit;

    /** @param onSubmit called when Enter is pressed */
    public ThemedTextField(int x, int y, int width, Component hint, int maxLength, Runnable onSubmit) {
        super(x, y, width, Theme.CONTROL_HEIGHT, TEXT_INSET, hint);
        this.onSubmit = onSubmit;
        setTextColor(Theme.text());
        setMaxLength(maxLength);
        setHint(Component.literal(Theme.fit(hint.getString(), getInnerWidth()))
                .withStyle(style -> style.withColor(Theme.textMuted() & 0xFFFFFF)));
    }

    @Override
    protected boolean pressKey(int keyCode) {
        if (keyCode != InputConstants.KEY_RETURN && keyCode != InputConstants.KEY_NUMPADENTER) return false;
        onSubmit.run();
        return true;
    }

    @Override
    protected void drawFrame(Canvas canvas) {
        if (isFocused()) Theme.box(canvas, getX(), getY(), width, height, Theme.control(), Theme.accent());
        else Theme.round(canvas, getX(), getY(), width, height, isHovered() ? Theme.controlHover() : Theme.control());
    }
}
