package com.void2.simplemusicplayer.platform;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Hides the differences between the versions of Minecraft from the screens of the mod. */
public abstract class BaseScreen extends Screen {
    /** Position of the mouse for what must not react to it. */
    protected static final int NOWHERE = -1;

    protected BaseScreen(Component title) {
        super(title);
    }

    /** Draws below the widgets; the blurred world or the panorama is there already. */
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
    public final void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        if (minecraft.level == null) extractPanorama(graphics, partialTick);
        extractBlurredBackground(graphics);
        minecraft.gui.hud.extractDeferredSubtitles();
        drawBackground(new Canvas(graphics));
    }

    @Override
    public final void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, isCovered() ? NOWHERE : mouseX, isCovered() ? NOWHERE : mouseY, partialTick);
        drawForeground(new Canvas(graphics), mouseX, mouseY);
    }

    @Override
    public final boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (click(event.x(), event.y()) || super.mouseClicked(event, doubleClick)) return true;
        // Clicking next to a text field ends typing.
        setFocused(null);
        return false;
    }

    @Override
    public final boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return turnWheel(scrollY) || super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public final boolean keyPressed(KeyEvent event) {
        return pressKey(event.key()) || super.keyPressed(event);
    }
}
