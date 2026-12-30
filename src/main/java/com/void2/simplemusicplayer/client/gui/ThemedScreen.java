package com.void2.simplemusicplayer.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import com.void2.simplemusicplayer.client.gui.widget.ContextMenu;
import com.void2.simplemusicplayer.client.gui.widget.ThemedButton;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Base of every screen of the mod: a centered panel with a title bar and a close button. Subclasses add their widgets
 * in {@link #buildContent()} inside the area described by {@link #left}, {@link #top}, {@link #right} and {@link #bottom}.
 */
public abstract class ThemedScreen extends Screen {
    private static final int SCREEN_MARGIN = 8;
    private static final int HEADER_BUTTON_INSET = (Theme.HEADER_HEIGHT - Theme.CONTROL_HEIGHT) / 2;
    private static final float MENU_LAYER = 400;
    private static final int NOWHERE = -1;

    protected final Screen parent;
    private final int maxPanelWidth;
    private final int maxPanelHeight;
    private int headerButtons;
    /** Right edge of the last tab, 0 if the title bar shows the title instead of tabs. */
    private int tabsEnd;
    private ContextMenu menu;

    protected int panelX;
    protected int panelY;
    protected int panelWidth;
    protected int panelHeight;

    /** Content area: inside the panel, below the title bar, without the padding. */
    protected int left;
    protected int top;
    protected int right;
    protected int bottom;

    protected ThemedScreen(Component title, Screen parent, int maxPanelWidth, int maxPanelHeight) {
        super(title);
        this.parent = parent;
        this.maxPanelWidth = maxPanelWidth;
        this.maxPanelHeight = maxPanelHeight;
    }

    protected abstract void buildContent();

    /** Height of the whole panel; a screen may make it depend on what it shows. */
    protected int wantedHeight(int contentWidth) {
        return maxPanelHeight;
    }

    /** Draws what is not a widget, on top of the widgets. */
    protected void renderContent(GuiGraphics graphics, int mouseX, int mouseY) {}

    @Override
    protected final void init() {
        panelWidth = Math.min(maxPanelWidth, width - 2 * SCREEN_MARGIN);
        panelHeight = Math.min(wantedHeight(panelWidth - 2 * Theme.PADDING), height - 2 * SCREEN_MARGIN);
        panelX = (width - panelWidth) / 2;
        panelY = (height - panelHeight) / 2;
        left = panelX + Theme.PADDING;
        right = panelX + panelWidth - Theme.PADDING;
        top = panelY + Theme.HEADER_HEIGHT + Theme.PADDING;
        bottom = panelY + panelHeight - Theme.PADDING;
        headerButtons = 0;
        tabsEnd = 0;
        menu = null;
        addHeaderButton(ThemedButton.icon(Icon.CLOSE, Theme.translate("close"), this::onClose));
        buildContent();
    }

    /** Places a button in the title bar, to the left of the ones added before. */
    protected final void addHeaderButton(ThemedButton button) {
        headerButtons++;
        addRenderableWidget(button.at(headerButtonsStart(), panelY + HEADER_BUTTON_INSET));
    }

    private int headerButtonsStart() {
        return panelX + panelWidth - HEADER_BUTTON_INSET - headerButtons * Theme.CONTROL_HEIGHT;
    }

    /** Adds a tab to the title bar; the first one takes the place of the title. Add the header buttons before. */
    protected final void addTab(Component label, BooleanSupplier selected, Runnable onSelect) {
        int x = tabsEnd == 0 ? left + Icon.SIZE + Theme.GAP : tabsEnd;
        int space = headerButtonsStart() - Theme.GAP - x;
        int tabWidth = Math.min(font.width(label) + 2 * Theme.PADDING, Math.max(Theme.CONTROL_HEIGHT, space));
        addRenderableWidget(ThemedButton.tab(label, tabWidth, () -> {
            onSelect.run();
            rebuildWidgets();
        }).highlightedWhen(selected).at(x, panelY));
        tabsEnd = x + tabWidth;
    }

    /** Adds two buttons at the bottom: the left one goes back, the right one does what the screen is for. */
    protected final void addAnswers(Component backLabel, Runnable back, Component acceptLabel, Runnable accept) {
        int buttonWidth = (contentWidth() - Theme.GAP) / 2;
        int y = bottom - Theme.CONTROL_HEIGHT;
        addRenderableWidget(ThemedButton.text(backLabel, buttonWidth, back).at(left, y));
        addRenderableWidget(ThemedButton.text(acceptLabel, buttonWidth, accept).primary().at(right - buttonWidth, y));
    }

    protected final int contentWidth() {
        return right - left;
    }

    protected final void openMenu(int x, int y, List<ContextMenu.Item> items) {
        menu = new ContextMenu(x, y, width, height, items);
    }

    /** True while the user enters text, so that letters are not taken for hotkeys. */
    public final boolean isTyping() {
        return getFocused() instanceof EditBox;
    }

    // ---- drawing ----

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (minecraft.level == null) renderPanorama(graphics, partialTick);
        renderBlurredBackground(partialTick);
        graphics.fill(0, 0, width, height, Theme.scrim());
        renderPanel(graphics);
    }

    /** Draws everything that lies below the widgets. */
    protected void renderPanel(GuiGraphics graphics) {
        Theme.panel(graphics, panelX, panelY, panelWidth, panelHeight);
        Theme.icon(graphics, Icon.MUSIC, left, panelY + (Theme.HEADER_HEIGHT - Icon.SIZE) / 2, Theme.accent());
        Theme.horizontalLine(graphics, panelX + 1, panelY + Theme.HEADER_HEIGHT, panelWidth - 2);
        if (tabsEnd > 0) return;
        int titleX = left + Icon.SIZE + Theme.PADDING;
        Theme.text(graphics, title, titleX, Theme.centerText(panelY, Theme.HEADER_HEIGHT),
                headerButtonsStart() - Theme.GAP - titleX, Theme.text());
    }

    @Override
    public final void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // Nothing below an open menu reacts to the mouse.
        int x = menu == null ? mouseX : NOWHERE;
        int y = menu == null ? mouseY : NOWHERE;
        super.render(graphics, x, y, partialTick);
        renderContent(graphics, x, y);
        if (menu == null) return;
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, MENU_LAYER);
        menu.render(graphics, mouseX, mouseY);
        graphics.pose().popPose();
    }

    // ---- input ----

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (menu != null) {
            ContextMenu clicked = menu;
            menu = null; // The chosen item may open another menu.
            clicked.click(mouseX, mouseY);
            return true;
        }
        // Clicking next to a text field ends typing.
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        setFocused(null);
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (menu != null) {
            menu.scroll(scrollY);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == InputConstants.KEY_ESCAPE && menu != null) {
            menu = null;
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    /** Keeps the game paused when opened from the pause menu and running when opened with a hotkey. */
    @Override
    public boolean isPauseScreen() {
        return parent != null && parent.isPauseScreen();
    }
}
