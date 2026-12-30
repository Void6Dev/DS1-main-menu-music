package com.void2.simplemusicplayer.platform;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Hides the differences between the versions of Minecraft from the screens of the mod. */
public abstract class BaseScreen extends Screen {
    /** Position of the mouse for what must not react to it. */
    protected static final int NOWHERE = -1;

    protected BaseScreen(Component title) {
        super(title);
    }

    /** Draws below the widgets; the world or the panorama is there already. */
    protected abstract void drawBackground(Canvas canvas);

    /** Draws over the widgets. */
    protected abstract void drawForeground(Canvas canvas, int mouseX, int mouseY);

    /** True while the widgets must not react to the mouse. */
    protected abstract boolean isCovered();

    /** Called before the widgets get a click. Returns true if they must not get it. */
    protected abstract boolean click(double mouseX, double mouseY);

    /** Called before the widgets get a turn of the wheel. Returns true if they must not get it. */
    protected abstract boolean turnWheel(double amount);

    /** Called before the widgets get a key. Returns true if they must not get it. */
    protected abstract boolean pressKey(int keyCode);

    @Override
    public final void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (minecraft.level == null) Panorama.draw(graphics, width, height, partialTick);
        drawBackground(new Canvas(graphics));
        super.render(graphics, isCovered() ? NOWHERE : mouseX, isCovered() ? NOWHERE : mouseY, partialTick);
        drawForeground(new Canvas(graphics), mouseX, mouseY);
    }

    @Override
    public final boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (click(mouseX, mouseY) || super.mouseClicked(mouseX, mouseY, button)) return true;
        // Clicking next to a text field ends typing.
        setFocused(null);
        return false;
    }

    /** The game tells the widget below the mouse, which may be another one than the one that was pressed. */
    @Override
    public final boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button != InputConstants.MOUSE_BUTTON_LEFT || !isDragging()) return false;
        setDragging(false);
        return getFocused() != null && getFocused().mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public final boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        return turnWheel(amount) || super.mouseScrolled(mouseX, mouseY, amount);
    }

    @Override
    public final boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        return pressKey(keyCode) || super.keyPressed(keyCode, scanCode, modifiers);
    }
}
