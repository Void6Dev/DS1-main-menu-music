package com.void2.simplemusicplayer.client.gui;

import com.void2.simplemusicplayer.client.MusicClient;
import com.void2.simplemusicplayer.client.gui.widget.ColorButton;
import com.void2.simplemusicplayer.client.gui.widget.ScrollList;
import com.void2.simplemusicplayer.client.gui.widget.ThemedButton;
import com.void2.simplemusicplayer.config.MusicConfig;
import com.void2.simplemusicplayer.library.Playlist;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/** Color and icon of a playlist. Icons come from a folder; a picture dropped on the window is added to it. */
public final class PlaylistLookScreen extends ThemedScreen {
    private static final Logger LOGGER = LoggerFactory.getLogger(PlaylistLookScreen.class);
    private static final int CELL = 20;
    private static final int ICON_SIZE = 16;
    private static final int HINT_LINE = 10;
    private static final int HINT_HEIGHT = 2 * HINT_LINE;
    /** How often to look for new files in the icon folder. */
    private static final int REFRESH_TICKS = 20;

    private final MusicClient client;
    private final Playlist playlist;
    private final Path iconFolder;
    /** Names of the icon files; an empty name stands for the default icon. */
    private List<String> icons = List.of("");
    private String color;
    private String icon;
    private int iconLabelY;
    private int hintY;
    private IconGrid grid;
    private int ticks;
    /** Name of the dropped file that is not a picture, empty if there was none. */
    private String badFile = "";

    public PlaylistLookScreen(Screen parent, MusicClient client, Playlist playlist) {
        super(Component.literal(playlist.name()), parent, 220, 178);
        this.client = client;
        this.playlist = playlist;
        this.iconFolder = client.library().paths().playlistIcons();
        this.color = playlist.color();
        this.icon = playlist.icon();
    }

    private int shownColor() {
        return color.isEmpty() ? Theme.accent() : MusicConfig.parseColor(color);
    }

    @Override
    protected void buildContent() {
        icons = findIcons();
        int swatchWidth = Theme.CONTROL_HEIGHT + Theme.GAP;
        int buttonWidth = (contentWidth() - swatchWidth - Theme.GAP) / 2;
        addRenderableWidget(new ColorButton(left, top, this::shownColor, this::pickColor));
        addRenderableWidget(ThemedButton.text(Theme.translate("color.pick"), buttonWidth, this::pickColor).at(left + swatchWidth, top));
        addRenderableWidget(ThemedButton.text(Theme.translate("color.default"), buttonWidth, () -> color = "")
                .highlightedWhen(() -> color.isEmpty()).at(right - buttonWidth, top));

        iconLabelY = top + Theme.CONTROL_HEIGHT + Theme.GAP;
        int gridY = iconLabelY + Theme.CONTROL_HEIGHT + 2;
        hintY = bottom - Theme.CONTROL_HEIGHT - Theme.PADDING - HINT_HEIGHT;
        int gridBottom = hintY - Theme.GAP;
        addRenderableWidget(ThemedButton.icon(Icon.FOLDER, Theme.translate("icon.open_folder"), () -> Util.getPlatform().openPath(iconFolder))
                .at(right - Theme.CONTROL_HEIGHT, iconLabelY));
        double scroll = grid == null ? 0 : grid.scroll();
        grid = addRenderableWidget(new IconGrid(left, gridY, contentWidth(), gridBottom - gridY));
        grid.scrollTo(scroll);

        addAnswers(CommonComponents.GUI_CANCEL, this::onClose, Theme.translate("save"), () -> {
            // The playlist may have got new tracks from a download while this screen was open.
            client.playlists().find(playlist.id()).ifPresent(current -> client.playlists().update(current.withLook(color, icon)));
            onClose();
        });
    }

    private void pickColor() {
        minecraft.setScreen(new ColorPickerScreen(this, Theme.translate("color"), shownColor(),
                picked -> color = MusicConfig.formatColor(picked)));
    }

    @Override
    public void tick() {
        if (++ticks % REFRESH_TICKS == 0 && !findIcons().equals(icons)) rebuildWidgets();
    }

    @Override
    public void onFilesDrop(List<Path> files) {
        for (Path file : files) {
            client.addPlaylistIcon(file).whenCompleteAsync((name, error) -> {
                if (error != null) LOGGER.warn("Unable to use {} as an icon: {}", file, error.toString());
                badFile = error == null ? "" : file.getFileName().toString();
                if (error != null) return;
                icon = name;
                if (minecraft.screen == this) rebuildWidgets();
            }, minecraft);
        }
    }

    private List<String> findIcons() {
        List<String> found = new ArrayList<>(List.of(""));
        if (!Files.isDirectory(iconFolder)) return found;
        try (Stream<Path> files = Files.list(iconFolder)) {
            files.map(file -> file.getFileName().toString()).filter(name -> name.toLowerCase(Locale.ROOT).endsWith(".png"))
                    .sorted(String.CASE_INSENSITIVE_ORDER).forEach(found::add);
        } catch (IOException e) {
            LOGGER.warn("Unable to read {}: {}", iconFolder, e.toString());
        }
        return found;
    }

    @Override
    protected void renderContent(GuiGraphics graphics, int mouseX, int mouseY) {
        Theme.text(graphics, Theme.translate("icon"), left, Theme.centerText(iconLabelY, Theme.CONTROL_HEIGHT),
                contentWidth() - Theme.CONTROL_HEIGHT - Theme.GAP, Theme.text());
        Component hint = badFile.isEmpty() ? Theme.translate("icon.hint") : Theme.translate("icon.bad_file", badFile);
        int y = hintY;
        for (FormattedCharSequence line : font.split(hint, contentWidth()).stream().limit(HINT_HEIGHT / HINT_LINE).toList()) {
            graphics.drawString(font, line, left, y, badFile.isEmpty() ? Theme.textMuted() : Theme.DANGER, false);
            y += HINT_LINE;
        }
    }

    /** Each row of the list holds as many icons as fit. */
    private final class IconGrid extends ScrollList<List<String>> {
        private final int columns;

        IconGrid(int x, int y, int width, int height) {
            super(x, y, width, height, CELL, Theme.translate("icon"));
            columns = (rowRight() - rowLeft()) / CELL;
            List<List<String>> rows = new ArrayList<>();
            for (int i = 0; i < icons.size(); i += columns) rows.add(icons.subList(i, Math.min(icons.size(), i + columns)));
            setRows(rows, Component.empty());
        }

        @Override
        protected void renderRow(GuiGraphics graphics, List<String> row, int index, int y, boolean hovered, int mouseX, int mouseY) {
            for (int column = 0; column < row.size(); column++) {
                String name = row.get(column);
                int x = rowLeft() + column * CELL;
                boolean underMouse = hovered && mouseX >= x && mouseX < x + CELL;
                boolean selected = name.equals(icon);
                if (underMouse || selected) {
                    Theme.box(graphics, x + 1, y + 1, CELL - 2, CELL - 2, underMouse ? Theme.controlHover() : Theme.control(),
                            selected ? Theme.accent() : Theme.controlHover());
                }
                int offset = (CELL - ICON_SIZE) / 2;
                if (name.isEmpty()) {
                    Theme.icon(graphics, Icon.MUSIC, x + (CELL - Icon.SIZE) / 2, y + (CELL - Icon.SIZE) / 2, shownColor());
                } else {
                    client.playlistIcons().draw(graphics, iconFolder.resolve(name), x + offset, y + offset, ICON_SIZE);
                }
            }
        }

        @Override
        protected void clickRow(List<String> row, double mouseX, double mouseY, int button) {
            int column = (int) (mouseX - rowLeft()) / CELL;
            if (column >= 0 && column < row.size()) icon = row.get(column);
        }

        @Override
        protected Component describe(List<String> row) {
            return Component.literal(String.join(", ", row));
        }
    }
}
