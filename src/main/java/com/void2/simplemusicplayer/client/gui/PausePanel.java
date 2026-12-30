package com.void2.simplemusicplayer.client.gui;

import com.void2.simplemusicplayer.client.MusicClient;
import com.void2.simplemusicplayer.client.gui.widget.NowPlaying;
import com.void2.simplemusicplayer.client.gui.widget.QueueList;
import com.void2.simplemusicplayer.client.gui.widget.SeekBar;
import com.void2.simplemusicplayer.client.gui.widget.ThemedButton;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.neoforge.client.event.ScreenEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** The player to the left of the pause menu. This widget is its background. */
public final class PausePanel extends AbstractWidget {
    private static final int SCREEN_MARGIN = 5;
    private static final int PADDING = 5;
    private static final int MAX_WIDTH = 150;
    private static final int MIN_WIDTH = 120;
    /** Half of the buttons of the pause menu and a gap. */
    private static final int MENU_HALF_WIDTH = 110;
    private static final int COVER_SIZE = 24;
    private static final int LIST_ROWS = 4;

    private final MusicClient client;

    private PausePanel(int x, int y, int width, int height, MusicClient client) {
        super(x, y, width, height, Theme.translate("title"));
        this.client = client;
        active = false; // Clicks go to the controls on it.
    }

    /** @return false if there is not enough space beside the menu */
    public static boolean addTo(ScreenEvent.Init.Post event, MusicClient client) {
        Screen screen = event.getScreen();
        int width = Math.min(MAX_WIDTH, screen.width / 2 - MENU_HALF_WIDTH);
        if (width < MIN_WIDTH) return false;

        int left = SCREEN_MARGIN + PADDING;
        int right = SCREEN_MARGIN + width - PADDING;
        int nowPlayingY = SCREEN_MARGIN + PADDING;
        int seekY = nowPlayingY + COVER_SIZE + Theme.GAP;
        int buttonsY = seekY + SeekBar.HEIGHT + Theme.GAP;
        int volumeY = buttonsY + Theme.CONTROL_HEIGHT + 1;
        int listY = volumeY + Theme.CONTROL_HEIGHT + Theme.GAP;
        int listHeight = LIST_ROWS * QueueList.ROW_HEIGHT;

        Consumer<AbstractWidget> target = event::addListener;
        target.accept(new PausePanel(SCREEN_MARGIN, SCREEN_MARGIN, width, listY + listHeight + PADDING - SCREEN_MARGIN, client));
        target.accept(new NowPlaying(left, nowPlayingY, right - left, COVER_SIZE, client));
        target.accept(new SeekBar(left, seekY, right - left, client));
        List<ThemedButton> buttons = new ArrayList<>(PlayerControls.transport(client.player()));
        buttons.add(PlayerControls.favorite(client));
        PlayerControls.addRow(target, (left + right - PlayerControls.rowWidth(buttons)) / 2, buttonsY, buttons);

        int openX = right - Theme.CONTROL_HEIGHT;
        int helpX = openX - Theme.CONTROL_HEIGHT;
        PlayerControls.addVolume(target, left, volumeY, helpX - Theme.PADDING - left, client.player());
        target.accept(ThemedButton.icon(Icon.HELP, Theme.translate("help"),
                () -> Minecraft.getInstance().setScreen(new HelpScreen(screen))).at(helpX, volumeY));
        target.accept(ThemedButton.icon(Icon.MUSIC, Theme.translate("open_player"), client::togglePlayerScreen).at(openX, volumeY));
        target.accept(new QueueList(left, listY, right - left, listHeight, client));
        return true;
    }

    public static boolean isShownOn(Screen screen) {
        return screen.children().stream().anyMatch(PausePanel.class::isInstance);
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        Theme.panel(graphics, getX(), getY(), width, height);
        NowPlaying.drawGlow(graphics, client, client.player().current().orElse(null), getX() + 1, getY() + 2, width - 2, height - 4);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {}
}
