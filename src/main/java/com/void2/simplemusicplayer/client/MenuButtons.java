package com.void2.simplemusicplayer.client;

import com.void2.simplemusicplayer.client.gui.PausePanel;
import com.void2.simplemusicplayer.client.gui.Theme;
import com.void2.simplemusicplayer.client.gui.widget.VanillaButton;
import com.void2.simplemusicplayer.client.gui.widget.VanillaButton.Picture;
import com.void2.simplemusicplayer.config.MusicConfig;
import com.void2.simplemusicplayer.platform.GameEvents;
import com.void2.simplemusicplayer.platform.Platform;
import com.void2.simplemusicplayer.player.MusicPlayer;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.util.List;
import java.util.Optional;

/** What the mod adds to the main menu and to the pause menu. */
final class MenuButtons {
    private static final int GAP = 4;
    private static final int STEP = VanillaButton.SIZE + GAP;

    private MenuButtons() {}

    static void listen(MusicClient client) {
        GameEvents.onScreenInit(setup -> {
            if (!client.isEnabled() || !MusicConfig.SHOW_MENU_BUTTONS.get()) return;
            if (setup.screen() instanceof TitleScreen) {
                addToTitle(setup, client);
            } else if (setup.screen() instanceof PauseScreen && showsMenu(setup) && !PausePanel.addTo(setup, client)) {
                addToCorner(setup, client);
            }
        });
    }

    /** False while the game is paused without its menu, with F3 and Escape. */
    private static boolean showsMenu(ScreenSetup setup) {
        return setup.widgets().stream().anyMatch(Button.class::isInstance);
    }

    /**
     * On both sides of the "Mods" button, above the buttons of the language and the accessibility settings. Moves
     * further away if another mod has put something there.
     */
    private static void addToTitle(ScreenSetup setup, MusicClient client) {
        List<AbstractWidget> widgets = setup.widgets().stream()
                .filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast).toList();
        AbstractWidget mods = widgets.stream().filter(MenuButtons::isModsButton).findFirst().orElse(null);
        if (mods == null) {
            addToCorner(setup, client);
            return;
        }
        int y = mods.getY();
        int muteX = mods.getX() - STEP;
        for (var taken = widgetAt(widgets, muteX, y); taken.isPresent(); taken = widgetAt(widgets, muteX, y)) {
            muteX = taken.get().getX() - STEP;
        }
        int openX = mods.getX() + mods.getWidth() + GAP;
        for (var taken = widgetAt(widgets, openX, y); taken.isPresent(); taken = widgetAt(widgets, openX, y)) {
            openX = taken.get().getX() + taken.get().getWidth() + GAP;
        }
        if (muteX < 0 || openX + VanillaButton.SIZE > setup.screen().width) {
            addToCorner(setup, client);
            return;
        }
        setup.target().accept(mute(muteX, y, client.player()));
        setup.target().accept(open(openX, y, client));
    }

    private static void addToCorner(ScreenSetup setup, MusicClient client) {
        int x = setup.screen().width - STEP;
        setup.target().accept(mute(x - STEP, GAP, client.player()));
        setup.target().accept(open(x, GAP, client));
    }

    private static VanillaButton open(int x, int y, MusicClient client) {
        return new VanillaButton(x, y, () -> client.player().isActive() ? Picture.NOTE_PLAYING : Picture.NOTE,
                () -> Theme.translate("open_player"), client::togglePlayerScreen);
    }

    private static VanillaButton mute(int x, int y, MusicPlayer player) {
        return new VanillaButton(x, y, () -> player.settings().muted() ? Picture.SOUND_OFF : Picture.SOUND_ON,
                () -> Theme.translate(player.settings().muted() ? "unmute" : "mute"), player::toggleMute);
    }

    /** What is in the way of a button. */
    private static Optional<AbstractWidget> widgetAt(List<AbstractWidget> widgets, int x, int y) {
        return widgets.stream().filter(widget -> Platform.isVisible(widget)
                && x < widget.getX() + widget.getWidth() && widget.getX() < x + VanillaButton.SIZE
                && y < widget.getY() + widget.getHeight() && widget.getY() < y + VanillaButton.SIZE).findFirst();
    }

    private static boolean isModsButton(GuiEventListener listener) {
        return listener instanceof AbstractWidget widget
                && widget.getMessage().getContents() instanceof TranslatableContents text && text.getKey().equals("fml.menu.mods");
    }
}
