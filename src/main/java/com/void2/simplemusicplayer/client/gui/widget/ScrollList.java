package com.void2.simplemusicplayer.client.gui.widget;

import com.void2.simplemusicplayer.client.gui.Theme;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Scrollable list with rows of equal height, drawn straight on the panel. Subclasses draw the rows and react to clicks
 * on them.
 */
public abstract class ScrollList<T> extends AbstractWidget {
    /** Reacts to the mouse in the whole width, but is drawn thinner. */
    private static final int SCROLLBAR_SPACE = 4;
    private static final int SCROLLBAR_WIDTH = 2;
    /** How fast the list glides to the place the mouse wheel has chosen. */
    private static final double GLIDE_MILLIS = 60;
    private static final int WHEEL_ROWS = 2;
    protected static final int LEFT_BUTTON = 0;
    protected static final int RIGHT_BUTTON = 1;

    protected final int rowHeight;
    private List<T> rows = List.of();
    private Component emptyText = Component.empty();
    private double scroll;
    /** What is on the screen; follows {@link #scroll} smoothly after a turn of the mouse wheel. */
    private double shownScroll;
    private long lastFrame;
    private boolean draggingScrollbar;
    private int hoveredRow = -1;

    protected ScrollList(int x, int y, int width, int height, int rowHeight, Component label) {
        super(x, y, width, height, label);
        this.rowHeight = rowHeight;
    }

    protected abstract void renderRow(GuiGraphics graphics, T row, int index, int y, boolean hovered, int mouseX, int mouseY);

    protected abstract void clickRow(T row, double mouseX, double mouseY, int button);

    protected abstract Component describe(T row);

    public final void setRows(List<T> rows, Component emptyText) {
        this.rows = rows;
        this.emptyText = emptyText;
        scrollTo(scroll);
    }

    public final List<T> rows() {
        return rows;
    }

    // ---- scrolling ----

    public final double scroll() {
        return scroll;
    }

    public final void scrollTo(double position) {
        scroll = Math.clamp(position, 0, maxScroll());
        shownScroll = scroll;
    }

    private int maxScroll() {
        return Math.max(0, rows.size() * rowHeight - height);
    }

    private void dragScrollbar(double mouseY) {
        int handle = scrollbarHandleHeight();
        double fraction = (mouseY - getY() - handle / 2.0) / Math.max(1, height - handle);
        scrollTo(fraction * maxScroll());
    }

    private int scrollbarHandleHeight() {
        return Math.clamp((long) height * height / Math.max(1, rows.size() * rowHeight), Math.min(12, height), height);
    }

    protected final int rowLeft() {
        return getX();
    }

    /** The space of the scrollbar is always kept free, so rows do not jump when it appears. */
    protected final int rowRight() {
        return getRight() - SCROLLBAR_SPACE;
    }

    protected final int rowY(int index) {
        return getY() + index * rowHeight - (int) shownScroll;
    }

    protected final int rowAt(double mouseY) {
        if (mouseY < getY() || mouseY >= getBottom()) return -1;
        int row = (int) Math.floor((mouseY - getY() + (int) shownScroll) / rowHeight);
        return row >= 0 && row < rows.size() ? row : -1;
    }

    // ---- input ----

    @Override
    protected boolean isValidClickButton(int button) {
        return button == LEFT_BUTTON || button == RIGHT_BUTTON;
    }

    @Override
    public final void onClick(double mouseX, double mouseY, int button) {
        if (maxScroll() > 0 && mouseX >= rowRight()) {
            draggingScrollbar = true;
            dragScrollbar(mouseY);
            return;
        }
        int row = rowAt(mouseY);
        if (row >= 0) clickRow(rows.get(row), mouseX, mouseY, button);
    }

    @Override
    protected void onDrag(double mouseX, double mouseY, double dragX, double dragY) {
        if (draggingScrollbar) dragScrollbar(mouseY);
    }

    @Override
    public void onRelease(double mouseX, double mouseY) {
        draggingScrollbar = false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!isMouseOver(mouseX, mouseY)) return false;
        scroll = Math.clamp(scroll - scrollY * WHEEL_ROWS * rowHeight, 0, maxScroll());
        return true;
    }

    // ---- drawing ----

    @Override
    protected final void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        update();
        glide();
        if (rows.isEmpty()) {
            renderEmptyText(graphics);
            return;
        }
        graphics.enableScissor(getX(), getY(), getRight(), getBottom());
        hoveredRow = isHovered() && mouseX < rowRight() ? rowAt(mouseY) : -1;
        int first = (int) (shownScroll / rowHeight);
        int last = Math.min(rows.size() - 1, (int) ((shownScroll + height) / rowHeight));
        for (int row = first; row <= last; row++) {
            renderRow(graphics, rows.get(row), row, rowY(row), row == hoveredRow, mouseX, mouseY);
        }
        renderOverlay(graphics);
        graphics.disableScissor();
        renderScrollbar(graphics);
    }

    private void glide() {
        long now = Util.getMillis();
        shownScroll += (scroll - shownScroll) * (1 - Math.exp((lastFrame - now) / GLIDE_MILLIS));
        if (Math.abs(scroll - shownScroll) < 0.5) shownScroll = scroll;
        lastFrame = now;
    }

    /** Background of a row that is chosen or under the mouse. */
    protected final void renderRowBackground(GuiGraphics graphics, int y, boolean selected, boolean hovered) {
        if (!selected && !hovered) return;
        Theme.round(graphics, rowLeft(), y, rowRight() - rowLeft(), rowHeight, selected ? Theme.selection() : Theme.control());
    }

    /** Called before every frame; a list may take over new rows here. */
    protected void update() {}

    /** Draws over the rows. */
    protected void renderOverlay(GuiGraphics graphics) {}

    private void renderScrollbar(GuiGraphics graphics) {
        int range = maxScroll();
        if (range == 0) return;
        int handle = scrollbarHandleHeight();
        int x = getRight() - SCROLLBAR_WIDTH;
        int y = getY() + (int) (shownScroll / range * (height - handle));
        graphics.fill(x, y, x + SCROLLBAR_WIDTH, y + handle, draggingScrollbar ? Theme.accent() : Theme.groove());
    }

    private void renderEmptyText(GuiGraphics graphics) {
        var lines = Theme.font().split(emptyText, width - 2 * Theme.PADDING);
        int lineHeight = Theme.font().lineHeight + 2;
        int y = getY() + (height - lines.size() * lineHeight) / 2;
        for (var line : lines) {
            graphics.drawString(Theme.font(), line, getX() + (width - Theme.font().width(line)) / 2, y, Theme.textMuted(), false);
            y += lineHeight;
        }
    }

    @Override
    public void playDownSound(SoundManager sounds) {
        // The music that starts is feedback enough.
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        output.add(NarratedElementType.TITLE, getMessage());
        if (hoveredRow >= 0 && hoveredRow < rows.size()) output.add(NarratedElementType.POSITION, describe(rows.get(hoveredRow)));
    }
}
