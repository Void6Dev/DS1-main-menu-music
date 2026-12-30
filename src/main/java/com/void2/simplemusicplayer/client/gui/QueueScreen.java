package com.void2.simplemusicplayer.client.gui;

import com.void2.simplemusicplayer.client.MusicClient;
import com.void2.simplemusicplayer.client.gui.widget.QueueList;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

/** The order in which tracks play, also when it is shuffled. */
public final class QueueScreen extends ThemedScreen {
    private static final int HINT_LINE = 10;

    private final MusicClient client;
    private List<FormattedCharSequence> hint = List.of();
    private int hintY;

    public QueueScreen(Screen parent, MusicClient client) {
        super(Theme.translate("queue"), parent, 260, 200);
        this.client = client;
    }

    @Override
    protected void buildContent() {
        hint = font.split(Theme.translate("queue.hint"), contentWidth());
        hintY = bottom - hint.size() * HINT_LINE + 2;
        addRenderableWidget(new QueueList(left, top, contentWidth(), hintY - Theme.PADDING - top, client));
    }

    @Override
    protected void renderContent(GuiGraphics graphics, int mouseX, int mouseY) {
        for (int i = 0; i < hint.size(); i++) graphics.drawString(font, hint.get(i), left, hintY + i * HINT_LINE, Theme.textMuted(), false);
    }
}
