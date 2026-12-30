package com.void2.simplemusicplayer.client.gui.widget;

import com.void2.simplemusicplayer.client.MusicClient;
import com.void2.simplemusicplayer.client.gui.Icon;
import com.void2.simplemusicplayer.client.gui.Theme;
import com.void2.simplemusicplayer.library.Track;
import com.void2.simplemusicplayer.player.PlayQueue.Entry;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * What was played, plays and will play, without covers; a click jumps to a track. Tracks the user has put in line have a
 * mark in front of them and can be taken out again.
 */
public final class QueueList extends ScrollList<Entry> {
    public static final int ROW_HEIGHT = 13;
    private static final int MARK_WIDTH = 2;

    private final MusicClient client;

    public QueueList(int x, int y, int width, int height, MusicClient client) {
        super(x, y, width, height, ROW_HEIGHT, Theme.translate("queue"));
        this.client = client;
        update();
        // The current track goes to the top, so the next ones are visible.
        scrollTo(client.player().lineupIndex() * ROW_HEIGHT);
    }

    @Override
    protected void update() {
        if (rows() != client.player().lineup()) setRows(client.player().lineup(), Theme.translate("empty.queue"));
    }

    private boolean isRemovable(Entry entry) {
        return entry.extra() && entry.index() != client.player().lineupIndex();
    }

    private int removeX() {
        return rowRight() - Icon.SIZE - 1;
    }

    @Override
    protected void clickRow(Entry entry, double mouseX, double mouseY, int button) {
        if (isRemovable(entry) && (button == RIGHT_BUTTON || mouseX >= removeX())) client.player().removeFromLine(entry);
        else if (button == LEFT_BUTTON) client.player().play(entry);
    }

    @Override
    protected void renderRow(GuiGraphics graphics, Entry entry, int index, int y, boolean hovered, int mouseX, int mouseY) {
        Track track = entry.track();
        int currentIndex = client.player().lineupIndex();
        boolean current = index == currentIndex;
        renderRowBackground(graphics, y, current, hovered);

        int textX = rowLeft() + Theme.GAP;
        int textY = Theme.centerText(y, rowHeight);
        if (entry.extra()) {
            graphics.fill(rowLeft(), y + 2, rowLeft() + MARK_WIDTH, y + rowHeight - 2, Theme.accent());
            textX += MARK_WIDTH;
        }
        int endX;
        if (hovered && isRemovable(entry)) {
            endX = removeX();
            Theme.icon(graphics, Icon.CLOSE, endX, y + (rowHeight - Icon.SIZE) / 2, mouseX >= endX ? Theme.text() : Theme.textMuted());
        } else {
            String duration = client.durations().get(track).map(Theme::formatTime).orElse("");
            endX = rowRight() - Theme.GAP - Theme.font().width(duration);
            Theme.text(graphics, duration, endX, textY, rowRight() - endX, Theme.textMuted());
        }
        int color = current ? Theme.accent() : index < currentIndex ? Theme.textMuted() : Theme.text();
        Theme.trackText(graphics, track, textX, textY, endX - Theme.GAP - textX, color);
    }

    @Override
    protected Component describe(Entry entry) {
        return Component.literal(entry.track().title());
    }
}
