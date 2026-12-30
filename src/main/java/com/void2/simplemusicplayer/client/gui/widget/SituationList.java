package com.void2.simplemusicplayer.client.gui.widget;

import com.void2.simplemusicplayer.client.MusicClient;
import com.void2.simplemusicplayer.client.gui.Theme;
import com.void2.simplemusicplayer.config.MusicChoice;
import com.void2.simplemusicplayer.config.MusicConfig;
import com.void2.simplemusicplayer.config.Situation;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;

/** Situations of the game and the music the user has chosen for them. */
public final class SituationList extends ScrollList<Situation> {
    @FunctionalInterface
    public interface Action {
        void openMenu(Situation situation, int x, int y);
    }

    private static final int ROW_HEIGHT = 16;

    private final MusicClient client;
    private final Action action;

    public SituationList(int x, int y, int width, int height, MusicClient client, Action action) {
        super(x, y, width, height, ROW_HEIGHT, Theme.translate("settings.situations"));
        this.client = client;
        this.action = action;
        setRows(List.of(Situation.values()), Component.empty());
    }

    public static Component nameOf(Situation situation) {
        return Theme.translate("situation." + situation.name().toLowerCase(Locale.ROOT));
    }

    @Override
    protected void clickRow(Situation situation, double mouseX, double mouseY, int button) {
        action.openMenu(situation, (int) mouseX, (int) mouseY);
    }

    @Override
    protected void renderRow(GuiGraphics graphics, Situation situation, int index, int y, boolean hovered, int mouseX, int mouseY) {
        renderRowBackground(graphics, y, client.situation().filter(situation::equals).isPresent(), hovered);
        int half = (rowRight() - rowLeft()) / 2;
        int textY = Theme.centerText(y, rowHeight);
        Theme.text(graphics, nameOf(situation), rowLeft() + Theme.GAP, textY, half - 2 * Theme.GAP, Theme.text());

        MusicChoice choice = MusicConfig.musicOf(situation);
        String music = Theme.fit(client.nameOf(choice).getString(), half - Theme.GAP);
        int color = choice.isNothing() ? Theme.textDisabled() : client.tracks(choice).isEmpty() ? Theme.textMuted() : Theme.accent();
        Theme.text(graphics, music, rowRight() - Theme.GAP - Theme.font().width(music), textY, half, color);
    }

    @Override
    protected Component describe(Situation situation) {
        return Component.empty().append(nameOf(situation)).append(": ").append(client.nameOf(MusicConfig.musicOf(situation)));
    }
}
