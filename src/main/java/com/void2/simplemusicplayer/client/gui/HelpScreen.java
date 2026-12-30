package com.void2.simplemusicplayer.client.gui;

import com.void2.simplemusicplayer.client.Keybind;
import com.void2.simplemusicplayer.client.gui.widget.ScrollList;
import com.void2.simplemusicplayer.client.gui.widget.ThemedButton;
import com.void2.simplemusicplayer.platform.Canvas;
import com.void2.simplemusicplayer.platform.Platform;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;

/** All hotkeys with their current keys and the places where they work. */
public final class HelpScreen extends ThemedScreen {
    public HelpScreen(Screen parent) {
        super(Theme.translate("help"), parent, 300, 196);
    }

    @Override
    protected void buildContent() {
        int buttonY = bottom - Theme.CONTROL_HEIGHT;
        KeyList list = addRenderableWidget(new KeyList(left, top, contentWidth(), buttonY - Theme.GAP - top));
        list.setRows(List.of(Keybind.values()), Component.empty());
        addRenderableWidget(ThemedButton.text(Theme.translate("help.change"), contentWidth(),
                () -> Platform.show(Platform.createControls(this))).at(left, buttonY));
    }

    private static final class KeyList extends ScrollList<Keybind> {
        private static final int ROW_HEIGHT = 14;
        private static final int KEY_COLUMN = 76;

        KeyList(int x, int y, int width, int height) {
            super(x, y, width, height, ROW_HEIGHT, Theme.translate("help"));
        }

        @Override
        protected void renderRow(Canvas canvas, Keybind keybind, int index, int y, boolean hovered, int mouseX, int mouseY) {
            Theme.key(canvas, Theme.fit(keybind.keyName(), KEY_COLUMN - 10), rowLeft(), y + 1);
            String place = Theme.translate("help.scope." + keybind.scope().name().toLowerCase(Locale.ROOT)).getString();
            int placeWidth = Theme.font().width(place);
            int textX = rowLeft() + KEY_COLUMN;
            int textY = Theme.centerText(y, ROW_HEIGHT);
            int placeX = rowRight() - Theme.GAP - placeWidth;
            Theme.text(canvas, keybind.description(), textX, textY, placeX - Theme.GAP - textX, Theme.text());
            Theme.text(canvas, place, placeX, textY, placeWidth, Theme.textMuted());
        }

        @Override
        protected void clickRow(Keybind keybind, double mouseX, double mouseY, int button) {}

        @Override
        protected Component describe(Keybind keybind) {
            return keybind.description();
        }
    }
}
