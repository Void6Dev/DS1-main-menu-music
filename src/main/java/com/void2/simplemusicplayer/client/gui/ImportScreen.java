package com.void2.simplemusicplayer.client.gui;

import com.void2.simplemusicplayer.client.MusicClient;
import com.void2.simplemusicplayer.client.gui.widget.ScrollList;
import com.void2.simplemusicplayer.client.gui.widget.ThemedButton;
import com.void2.simplemusicplayer.client.gui.widget.ThemedTextField;
import com.void2.simplemusicplayer.config.MusicConfig;
import com.void2.simplemusicplayer.download.LengthLimit;
import com.void2.simplemusicplayer.download.RemotePlaylist;
import com.void2.simplemusicplayer.download.RemoteTrack;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.BitSet;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;

/** Lets the user choose which tracks of a playlist to download. */
public final class ImportScreen extends ThemedScreen {
    private static final int MAX_HEIGHT = 224;
    private static final int ROW_HEIGHT = 16;
    private static final int SELECT_WIDTH = 80;
    private static final int NOTE_HEIGHT = 12;

    private final MusicClient client;
    private final RemotePlaylist playlist;
    /** Numbers of the tracks that will be downloaded, and of those that are in the library already. */
    private final BitSet chosen = new BitSet();
    private final BitSet saved = new BitSet();
    private LengthLimit appliedLimit;
    private String name;
    private double scroll;
    private TrackChoice list;
    private int summaryY;

    public ImportScreen(Screen parent, MusicClient client, RemotePlaylist playlist) {
        super(Theme.translate("import.title"), parent, 300, MAX_HEIGHT);
        this.client = client;
        this.playlist = playlist;
        this.name = playlist.name();
        for (int i = 0; i < playlist.tracks().size(); i++) {
            saved.set(i, client.downloads().isSaved(playlist.tracks().get(i)));
        }
    }

    /** Chooses everything that is not too long, at first and after a change of the setting. */
    private void applyLimit() {
        LengthLimit limit = MusicConfig.IMPORT_MAX_LENGTH.get();
        if (limit == appliedLimit) return;
        appliedLimit = limit;
        for (int i = 0; i < playlist.tracks().size(); i++) chosen.set(i, limit.allows(playlist.tracks().get(i)));
    }

    @Override
    protected void buildContent() {
        applyLimit();
        addHeaderButton(ThemedButton.icon(Icon.SETTINGS, Theme.translate("settings.import"),
                () -> minecraft.setScreen(new SettingsScreen(this, client, SettingsScreen.Tab.IMPORT))));
        int y = top;
        if (MusicConfig.IMPORT_PLAYLIST.get()) {
            ThemedTextField field = new ThemedTextField(left, y, contentWidth(), Theme.translate("playlist.new"), 200, this::accept);
            field.setValue(name);
            field.setResponder(text -> name = text);
            addRenderableWidget(field);
            y += Theme.CONTROL_HEIGHT + Theme.GAP;
        }
        summaryY = y;
        addRenderableWidget(ThemedButton.text(() -> Theme.translate(allChosen() ? "import.none" : "import.all"), SELECT_WIDTH,
                () -> chosen.set(0, playlist.tracks().size(), !allChosen())).at(right - SELECT_WIDTH, y));
        y += Theme.CONTROL_HEIGHT + Theme.GAP;

        int listBottom = bottom - Theme.CONTROL_HEIGHT - Theme.PADDING - (playlist.complete() ? 0 : NOTE_HEIGHT);
        if (list != null) scroll = list.scroll();
        // Only whole rows: half a check box at the end looks like a mistake.
        list = addRenderableWidget(new TrackChoice(left, y, contentWidth(), (listBottom - y) / ROW_HEIGHT * ROW_HEIGHT));
        list.scrollTo(scroll);

        int buttonWidth = (contentWidth() - Theme.GAP) / 2;
        int buttonY = bottom - Theme.CONTROL_HEIGHT;
        addRenderableWidget(ThemedButton.text(CommonComponents.GUI_CANCEL, buttonWidth, this::onClose).at(left, buttonY));
        addRenderableWidget(ThemedButton.text(() -> Theme.translate(isExtension() ? "import.extend" : "download.start"), buttonWidth, this::accept)
                .primary().enabledWhen(() -> !chosen.isEmpty()).at(right - buttonWidth, buttonY));
    }

    private boolean allChosen() {
        return chosen.cardinality() == playlist.tracks().size();
    }

    /** True if the tracks go into a playlist that the user has already. */
    private boolean isExtension() {
        return MusicConfig.IMPORT_PLAYLIST.get() && client.findByName(name).isPresent();
    }

    private void accept() {
        if (chosen.isEmpty()) return;
        List<RemoteTrack> tracks = chosen.stream().mapToObj(playlist.tracks()::get).toList();
        client.downloads().importTracks(playlist, tracks, name.isBlank() ? playlist.name() : name.strip(), MusicConfig.importOptions());
        minecraft.setScreen(parent);
    }

    @Override
    public void onClose() {
        client.downloads().dismiss();
        super.onClose();
    }

    // ---- drawing ----

    @Override
    protected void renderContent(GuiGraphics graphics, int mouseX, int mouseY) {
        int width = contentWidth() - SELECT_WIDTH - Theme.GAP;
        Theme.text(graphics, summary(), left, Theme.centerText(summaryY, Theme.CONTROL_HEIGHT), width, Theme.textMuted());
        if (playlist.complete()) return;
        Theme.text(graphics, Theme.translate("import.incomplete", playlist.tracks().size()), left,
                bottom - Theme.CONTROL_HEIGHT - Theme.PADDING - Theme.TEXT_HEIGHT, contentWidth(), Theme.textMuted());
    }

    /** "12 of 50 · about 48 MB" */
    private Component summary() {
        Component count = Theme.translate("import.chosen", chosen.cardinality(), playlist.tracks().size());
        double seconds = chosen.stream().filter(i -> !saved.get(i)).mapToDouble(i -> playlist.tracks().get(i).seconds()).sum();
        if (seconds == 0) return count;
        long megabytes = Math.max(1, Math.round(MusicConfig.IMPORT_QUALITY.get().megabytes(seconds)));
        return Component.empty().append(count).append(" · ").append(Theme.translate("import.size", megabytes));
    }

    /** Rows with check boxes. Dragging over them gives all the same mark as the first one. */
    private final class TrackChoice extends ScrollList<Integer> {
        private boolean marking;
        private boolean mark;

        TrackChoice(int x, int y, int width, int height) {
            super(x, y, width, height, ROW_HEIGHT, Theme.translate("tracks"));
            setRows(IntStream.range(0, playlist.tracks().size()).boxed().toList(), Component.empty());
        }

        @Override
        protected void clickRow(Integer index, double mouseX, double mouseY, int button) {
            marking = true;
            mark = !chosen.get(index);
            chosen.set(index, mark);
        }

        @Override
        protected void onDrag(double mouseX, double mouseY, double dragX, double dragY) {
            super.onDrag(mouseX, mouseY, dragX, dragY);
            int row = rowAt(mouseY);
            if (marking && row >= 0) chosen.set(row, mark);
        }

        @Override
        public void onRelease(double mouseX, double mouseY) {
            super.onRelease(mouseX, mouseY);
            marking = false;
        }

        @Override
        protected void renderRow(GuiGraphics graphics, Integer index, int row, int y, boolean hovered, int mouseX, int mouseY) {
            RemoteTrack track = playlist.tracks().get(index);
            boolean checked = chosen.get(index);
            renderRowBackground(graphics, y, false, hovered);
            Theme.checkBox(graphics, rowLeft() + 3, y + (rowHeight - Theme.CHECK_BOX) / 2, checked);

            String end = saved.get(index) ? Theme.translate("import.saved").getString()
                    : track.seconds() > 0 ? Theme.formatTime(track.seconds()) : "";
            int endX = rowRight() - Theme.GAP - Theme.font().width(end);
            int textY = Theme.centerText(y, rowHeight);
            Theme.text(graphics, end, endX, textY, rowRight() - endX, saved.get(index) ? Theme.accent() : Theme.textMuted());
            int textX = rowLeft() + Theme.CHECK_BOX + 3 + Theme.PADDING;
            // Many videos name the artist in the title.
            boolean named = track.title().toLowerCase(Locale.ROOT).contains(track.author().toLowerCase(Locale.ROOT));
            Theme.trackText(graphics, track.title(), named ? "" : track.author(), textX, textY, endX - Theme.PADDING - textX,
                    checked ? Theme.text() : Theme.textDisabled(), checked ? Theme.textMuted() : Theme.textDisabled());
        }

        @Override
        protected Component describe(Integer index) {
            return Component.literal(playlist.tracks().get(index).title());
        }
    }
}
