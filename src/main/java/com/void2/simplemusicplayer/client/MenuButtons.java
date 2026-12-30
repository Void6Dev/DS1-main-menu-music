package com.void2.simplemusicplayer.client;

import com.void2.simplemusicplayer.client.gui.PausePanel;
import com.void2.simplemusicplayer.client.gui.Theme;
import com.void2.simplemusicplayer.client.gui.widget.VanillaButton;
import com.void2.simplemusicplayer.client.gui.widget.VanillaButton.Picture;
import com.void2.simplemusicplayer.config.MusicConfig;
import com.void2.simplemusicplayer.player.MusicPlayer;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ScreenEvent;

import java.util.List;

/** What the mod adds to the main menu and to the pause menu. */
final class MenuButtons {
    private static final int GAP = 4;
    private static final int STEP = VanillaButton.SIZE + GAP;

    private MenuButtons() {}

    static void listen(IEventBus gameBus, MusicClient client) {
        gameBus.addListener(ScreenEvent.Init.Post.class, event -> {
            if (!client.isEnabled() || !MusicConfig.SHOW_MENU_BUTTONS.get()) return;
            Screen screen = event.getScreen();
            if (screen instanceof TitleScreen) {
                addToTitle(event, client);
            } else if (screen instanceof PauseScreen pause && pause.showsPauseMenu() && !PausePanel.addTo(event, client)) {
                addToCorner(event, client);
            }
        });
    }

    /**
     * On both sides of the "Mods" button, above the buttons of the language and the accessibility settings. Moves
     * further away if another mod has put something there.
     */
    private static void addToTitle(ScreenEvent.Init.Post event, MusicClient client) {
        List<AbstractWidget> widgets = event.getListenersList().stream()
                .filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast).toList();
        AbstractWidget mods = widgets.stream().filter(MenuButtons::isModsButton).findFirst().orElse(null);
        if (mods == null) {
            addToCorner(event, client);
            return;
        }
        int y = mods.getY();
        int muteX = mods.getX() - STEP;
        while (isTaken(widgets, muteX, y)) muteX -= STEP;
        int openX = mods.getRight() + GAP;
        while (isTaken(widgets, openX, y)) openX += STEP;
        if (muteX < 0 || openX + VanillaButton.SIZE > event.getScreen().width) {
            addToCorner(event, client);
            return;
        }
        event.addListener(mute(muteX, y, client.player()));
        event.addListener(open(openX, y, client));
    }

    private static void addToCorner(ScreenEvent.Init.Post event, MusicClient client) {
        int x = event.getScreen().width - STEP;
        event.addListener(mute(x - STEP, GAP, client.player()));
        event.addListener(open(x, GAP, client));
    }

    private static VanillaButton open(int x, int y, MusicClient client) {
        return new VanillaButton(x, y, () -> client.player().isActive() ? Picture.NOTE_PLAYING : Picture.NOTE,
                () -> Theme.translate("open_player"), client::togglePlayerScreen);
    }

    private static VanillaButton mute(int x, int y, MusicPlayer player) {
        return new VanillaButton(x, y, () -> player.settings().muted() ? Picture.SOUND_OFF : Picture.SOUND_ON,
                () -> Theme.translate(player.settings().muted() ? "unmute" : "mute"), player::toggleMute);
    }

    private static boolean isTaken(List<AbstractWidget> widgets, int x, int y) {
        return widgets.stream().anyMatch(widget -> widget.visible
                && x < widget.getRight() && widget.getX() < x + VanillaButton.SIZE
                && y < widget.getBottom() && widget.getY() < y + VanillaButton.SIZE);
    }

    private static boolean isModsButton(GuiEventListener listener) {
        return listener instanceof AbstractWidget widget
                && widget.getMessage().getContents() instanceof TranslatableContents text && text.getKey().equals("fml.menu.mods");
    }
}
