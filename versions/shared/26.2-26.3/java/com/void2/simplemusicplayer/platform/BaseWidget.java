package com.void2.simplemusicplayer.platform;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;

/** Hides the differences between the versions of Minecraft from the widgets of the mod. */
public abstract class BaseWidget extends AbstractWidget {
    protected static final int LEFT_BUTTON = InputConstants.MOUSE_BUTTON_LEFT;
    protected static final int RIGHT_BUTTON = InputConstants.MOUSE_BUTTON_RIGHT;

    protected BaseWidget(int x, int y, int width, int height, Component label) {
        super(x, y, width, height, label);
    }

    protected abstract void draw(Canvas canvas, int mouseX, int mouseY);

    /** Which buttons of the mouse can press the widget. */
    protected boolean reactsTo(int button) {
        return button == LEFT_BUTTON;
    }

    protected void press(double mouseX, double mouseY, int button) {}

    /** Called for every movement while the left button is held, wherever the mouse is. */
    protected void drag(double mouseX, double mouseY) {}

    protected void release() {}

    /** Called when the mouse is over the widget. Returns false if the widget has no use for it. */
    protected boolean turnWheel(double amount) {
        return false;
    }

    /** Called for keys without a modifier while the widget has the focus. Returns false if the widget has no use for it. */
    protected boolean pressKey(int keyCode) {
        return false;
    }

    @Override
    protected final void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        draw(new Canvas(graphics), mouseX, mouseY);
    }

    @Override
    protected final boolean isValidClickButton(MouseButtonInfo button) {
        return reactsTo(button.button());
    }

    @Override
    public final void onClick(MouseButtonEvent event, boolean doubleClick) {
        press(event.x(), event.y(), event.button());
    }

    @Override
    protected final void onDrag(MouseButtonEvent event, double dragX, double dragY) {
        drag(event.x(), event.y());
    }

    @Override
    public final void onRelease(MouseButtonEvent event) {
        release();
    }

    @Override
    public final boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return isMouseOver(mouseX, mouseY) && turnWheel(scrollY);
    }

    @Override
    public final boolean keyPressed(KeyEvent event) {
        // The modifiers also contain Num Lock and Caps Lock, which do not matter here.
        boolean plain = !event.hasShiftDown() && !event.hasControlDown() && !event.hasAltDown();
        return plain && pressKey(event.key());
    }
}
