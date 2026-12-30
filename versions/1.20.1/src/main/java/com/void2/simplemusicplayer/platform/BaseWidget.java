package com.void2.simplemusicplayer.platform;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;

/** Hides the differences between the versions of Minecraft from the widgets of the mod. */
public abstract class BaseWidget extends AbstractWidget {
    protected static final int LEFT_BUTTON = 0;
    protected static final int RIGHT_BUTTON = 1;

    private int pressedButton;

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

    public final int getRight() {
        return getX() + width;
    }

    public final int getBottom() {
        return getY() + height;
    }

    @Override
    protected final void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        draw(new Canvas(graphics), mouseX, mouseY);
    }

    @Override
    protected final boolean isValidClickButton(int button) {
        return reactsTo(button);
    }

    @Override
    public final boolean mouseClicked(double mouseX, double mouseY, int button) {
        pressedButton = button;
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public final void onClick(double mouseX, double mouseY) {
        press(mouseX, mouseY, pressedButton);
    }

    @Override
    protected final void onDrag(double mouseX, double mouseY, double dragX, double dragY) {
        drag(mouseX, mouseY);
    }

    @Override
    public final void onRelease(double mouseX, double mouseY) {
        release();
    }

    @Override
    public final boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        return isMouseOver(mouseX, mouseY) && turnWheel(amount);
    }

    @Override
    public final boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        return modifiers == 0 && pressKey(keyCode);
    }
}
