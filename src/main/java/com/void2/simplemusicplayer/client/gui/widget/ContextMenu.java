package com.void2.simplemusicplayer.client.gui.widget;

import com.void2.simplemusicplayer.Java17;
import com.void2.simplemusicplayer.client.gui.Theme;
import com.void2.simplemusicplayer.platform.Canvas;
import net.minecraft.network.chat.Component;

import java.util.List;

/** A list of actions at the mouse pointer. The screen shows one at a time and closes it after any click. */
public final class ContextMenu {
    /** @param dangerous for actions that delete something */
    public record Item(Component label, Runnable action, boolean dangerous) {
        public Item(Component label, Runnable action) {
            this(label, action, false);
        }
    }

    private static final int ITEM_HEIGHT = 14;
    private static final int MAX_WIDTH = 180;
    private static final int SCREEN_MARGIN = 4;

    private final List<Item> items;
    private final int x;
    private final int y;
    private final int width;
    private final int visibleItems;
    private int firstItem;

    public ContextMenu(int x, int y, int screenWidth, int screenHeight, List<Item> items) {
        this.items = items;
        int widest = items.stream().mapToInt(item -> Theme.font().width(item.label())).max().orElse(0);
        width = Math.min(widest + 2 * Theme.PADDING, MAX_WIDTH);
        visibleItems = Math.min(items.size(), (screenHeight - 2 * SCREEN_MARGIN - 2) / ITEM_HEIGHT);
        this.x = Math.max(SCREEN_MARGIN, Math.min(x, screenWidth - width - SCREEN_MARGIN));
        this.y = Math.max(SCREEN_MARGIN, Math.min(y, screenHeight - height() - SCREEN_MARGIN));
    }

    private int height() {
        return visibleItems * ITEM_HEIGHT + 2;
    }

    public void scroll(double amount) {
        firstItem = Java17.clamp(firstItem - (int) Math.signum(amount), 0, items.size() - visibleItems);
    }

    public void click(double mouseX, double mouseY) {
        int item = itemAt(mouseX, mouseY);
        if (item >= 0) items.get(item).action().run();
    }

    private int itemAt(double mouseX, double mouseY) {
        if (mouseX < x || mouseX >= x + width || mouseY < y + 1 || mouseY >= y + height() - 1) return -1;
        return firstItem + (int) (mouseY - y - 1) / ITEM_HEIGHT;
    }

    public void render(Canvas canvas, int mouseX, int mouseY) {
        Theme.box(canvas, x, y, width, height(), Theme.control(), Theme.controlBorder());
        int hovered = itemAt(mouseX, mouseY);
        for (int row = 0; row < visibleItems; row++) {
            Item item = items.get(firstItem + row);
            int itemY = y + 1 + row * ITEM_HEIGHT;
            if (firstItem + row == hovered) canvas.fill(x + 1, itemY, x + width - 1, itemY + ITEM_HEIGHT, Theme.controlHover());
            Theme.text(canvas, item.label(), x + Theme.PADDING, Theme.centerText(itemY, ITEM_HEIGHT),
                    width - 2 * Theme.PADDING, item.dangerous() ? Theme.DANGER : Theme.text());
        }
        if (firstItem + visibleItems < items.size()) {
            canvas.fill(x + 1, y + height() - 2, x + width - 1, y + height() - 1, Theme.accent());
        }
        if (firstItem > 0) canvas.fill(x + 1, y + 1, x + width - 1, y + 2, Theme.accent());
    }
}
