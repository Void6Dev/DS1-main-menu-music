package com.void2.simplemusicplayer.client.gui.widget;

import com.void2.simplemusicplayer.client.MusicClient;
import com.void2.simplemusicplayer.client.gui.Icon;
import com.void2.simplemusicplayer.client.gui.Theme;
import com.void2.simplemusicplayer.library.Playlist;
import com.void2.simplemusicplayer.library.TrackSource;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** All tracks, favorites, music of the game and the playlists of the user. */
public final class SourceList extends ScrollList<TrackSource> {
    public interface Actions {
        void open(TrackSource source);

        void openMenu(Playlist playlist, int x, int y);
    }

    private static final int ROW_HEIGHT = 16;

    private final MusicClient client;
    private final Supplier<TrackSource> opened;
    private final Actions actions;
    private final Map<TrackSource, Integer> sizes = new HashMap<>();
    private int shownRevision = -1;

    public SourceList(int x, int y, int width, int height, MusicClient client, Supplier<TrackSource> opened, Actions actions) {
        super(x, y, width, height, ROW_HEIGHT, Theme.translate("playlists"));
        this.client = client;
        this.opened = opened;
        this.actions = actions;
        update();
    }

    @Override
    protected void update() {
        if (shownRevision == client.revision()) return;
        shownRevision = client.revision();
        List<TrackSource> sources = new ArrayList<>(List.of(TrackSource.ALL, TrackSource.FAVORITES, TrackSource.GAME_MUSIC));
        client.playlists().all().forEach(playlist -> sources.add(TrackSource.of(playlist)));
        setRows(sources, Component.empty());
        sizes.clear();
        for (TrackSource source : sources) sizes.put(source, client.playlists().tracks(source, client.library()).size());
    }

    @Override
    protected void clickRow(TrackSource source, double mouseX, double mouseY, int button) {
        var playlist = client.playlists().find(source.playlistId());
        boolean onMenu = button == RIGHT_BUTTON || mouseX >= rowRight() - Icon.SIZE;
        if (onMenu && playlist.isPresent()) actions.openMenu(playlist.get(), (int) mouseX, (int) mouseY);
        else if (button == LEFT_BUTTON) actions.open(source);
    }

    @Override
    protected void renderRow(GuiGraphics graphics, TrackSource source, int index, int y, boolean hovered, int mouseX, int mouseY) {
        int color = client.colorOf(source);
        boolean selected = source.equals(opened.get());
        renderRowBackground(graphics, y, selected, hovered);

        int iconX = rowLeft() + 3;
        int iconY = y + (rowHeight - Icon.SIZE) / 2;
        var playlist = client.playlists().find(source.playlistId());
        boolean custom = playlist.isPresent() && !playlist.get().icon().isEmpty() && client.playlistIcons().draw(graphics,
                client.library().paths().playlistIcons().resolve(playlist.get().icon()), iconX, iconY, Icon.SIZE);
        if (!custom) Theme.icon(graphics, defaultIcon(source), iconX, iconY, color);

        // The button of the menu takes the place of the number of tracks.
        boolean menu = hovered && playlist.isPresent();
        String size = String.valueOf(sizes.get(source));
        int endX = rowRight() - (menu ? Icon.SIZE : Theme.GAP + Theme.font().width(size));
        int textX = iconX + Icon.SIZE + Theme.GAP + 1;
        int textY = Theme.centerText(y, rowHeight);
        Theme.text(graphics, client.nameOf(source), textX, textY, endX - Theme.GAP - textX, selected || hovered ? Theme.text() : Theme.textMuted());
        if (menu) Theme.icon(graphics, Icon.DOTS, endX, iconY, mouseX >= endX ? Theme.text() : Theme.textMuted());
        else Theme.text(graphics, size, endX, textY, rowRight() - endX, Theme.textDisabled());
    }

    private static Icon defaultIcon(TrackSource source) {
        return switch (source.kind()) {
            case FAVORITES -> Icon.HEART;
            case GAME_MUSIC -> Icon.BLOCK;
            case ALL, PLAYLIST -> Icon.MUSIC;
        };
    }

    @Override
    protected Component describe(TrackSource source) {
        return client.nameOf(source);
    }
}
