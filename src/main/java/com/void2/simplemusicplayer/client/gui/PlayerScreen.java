package com.void2.simplemusicplayer.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import com.void2.simplemusicplayer.client.BrowseState;
import com.void2.simplemusicplayer.client.MusicClient;
import com.void2.simplemusicplayer.client.SortOrder;
import com.void2.simplemusicplayer.client.gui.widget.ContextMenu;
import com.void2.simplemusicplayer.client.gui.widget.NowPlaying;
import com.void2.simplemusicplayer.client.gui.widget.SeekBar;
import com.void2.simplemusicplayer.client.gui.widget.SituationList;
import com.void2.simplemusicplayer.client.gui.widget.SourceList;
import com.void2.simplemusicplayer.client.gui.widget.ThemedButton;
import com.void2.simplemusicplayer.client.gui.widget.ThemedTextField;
import com.void2.simplemusicplayer.client.gui.widget.TrackList;
import com.void2.simplemusicplayer.config.MusicChoice;
import com.void2.simplemusicplayer.config.MusicConfig;
import com.void2.simplemusicplayer.config.Situation;
import com.void2.simplemusicplayer.download.DownloadStatus;
import com.void2.simplemusicplayer.download.DownloadStatus.Phase;
import com.void2.simplemusicplayer.download.ExternalTool;
import com.void2.simplemusicplayer.download.MediaLink;
import com.void2.simplemusicplayer.library.Playlist;
import com.void2.simplemusicplayer.library.Track;
import com.void2.simplemusicplayer.library.TrackSource;
import com.void2.simplemusicplayer.library.TrackSource.Kind;
import com.void2.simplemusicplayer.player.MusicPlayer;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Main screen: playlists on the left, tracks on the right and the current track in a bar at the bottom. The second tab
 * downloads music by link.
 */
public final class PlayerScreen extends ThemedScreen {
    private static final int MAX_WIDTH = 340;
    private static final int NOTICE_TICKS = 80;
    private static final int MAX_HEIGHT = 208;
    private static final int SIDE_BAR = 98;
    private static final int PLAYER_BAR = 48;
    private static final int COVER_SIZE = 24;
    private static final int VOLUME_WIDTH = 58;
    private static final int STATUS_HEIGHT = 12;
    private static final int SORT_WIDTH = 40;
    private static final int LINE_HEIGHT = 12;

    /** Everything that decides which rows the track list shows. */
    private record ListContents(int revision, TrackSource source, SortOrder sort, String search, int knownDurations) {}

    private final MusicClient client;
    private final MusicPlayer player;
    private final BrowseState state;

    private boolean linkInvalid;
    private ListContents shown;
    private TrackList trackList;
    private SourceList sourceList;
    /** The user orders playlists by hand, so for them the button for the look takes the place of the one for the order. */
    private ThemedButton sortButton;
    private ThemedButton lookButton;
    private ThemedTextField linkField;
    /** Upper edge of the bar with the current track. */
    private int barY;
    /** Answer to what the user has just done; disappears after a while. */
    private Component notice;
    private int noticeTicks;

    public PlayerScreen(Screen parent, MusicClient client) {
        super(Theme.translate("title"), parent, MAX_WIDTH, MAX_HEIGHT);
        this.client = client;
        this.player = client.player();
        this.state = client.browseState();
        client.library().refresh();
    }

    // ---- layout ----

    @Override
    protected void buildContent() {
        addHeaderButton(ThemedButton.icon(Icon.SETTINGS, Theme.translate("settings"), () -> minecraft.setScreen(new SettingsScreen(this, client))));
        addHeaderButton(ThemedButton.icon(Icon.EQUALIZER, Theme.translate("sound"), () -> minecraft.setScreen(new SoundScreen(this, player)))
                .highlightedWhen(() -> player.settings().equalizer().enabled() || player.settings().speed() != 1f));
        addHeaderButton(ThemedButton.icon(Icon.FOLDER, Theme.translate("open_folder"),
                () -> Util.getPlatform().openPath(client.library().paths().root())));
        addHeaderButton(ThemedButton.icon(Icon.QUEUE, Theme.translate("queue"), () -> minecraft.setScreen(new QueueScreen(this, client))));
        addHeaderButton(ThemedButton.icon(Icon.HELP, Theme.translate("help"), () -> minecraft.setScreen(new HelpScreen(this))));
        addTab(Theme.translate("tab.library"), () -> !state.linkTab, () -> state.linkTab = false);
        addTab(Theme.translate("tab.link"), () -> state.linkTab, () -> state.linkTab = true);

        barY = panelY + panelHeight - PLAYER_BAR;
        trackList = null;
        sourceList = null;
        if (state.linkTab) buildLinkTab();
        else buildLibraryTab();
        buildPlayerBar();
    }

    private void buildPlayerBar() {
        int y = barY + Theme.PADDING;
        int buttonY = y + (COVER_SIZE - Theme.CONTROL_HEIGHT) / 2;
        int volumeX = right - VOLUME_WIDTH;
        List<ThemedButton> buttons = new ArrayList<>(PlayerControls.transport(player));
        buttons.add(PlayerControls.stop(player));
        buttons.add(PlayerControls.favorite(client));
        int buttonsX = volumeX - Theme.PADDING - PlayerControls.rowWidth(buttons);
        addRenderableWidget(new NowPlaying(left, y, buttonsX - Theme.PADDING - left, COVER_SIZE, client));
        PlayerControls.addRow(this::addRenderableWidget, buttonsX, buttonY, buttons);
        PlayerControls.addVolume(this::addRenderableWidget, volumeX, buttonY, VOLUME_WIDTH, player);
        addRenderableWidget(new SeekBar(left, y + COVER_SIZE + Theme.GAP, contentWidth(), client));
    }

    private void buildLibraryTab() {
        int listTop = panelY + Theme.HEADER_HEIGHT + 1 + Theme.GAP;
        int listBottom = barY - Theme.GAP;
        int sideX = panelX + Theme.GAP;
        int sideWidth = SIDE_BAR - 2 * Theme.GAP;
        int createY = listBottom - Theme.CONTROL_HEIGHT;
        sourceList = addRenderableWidget(new SourceList(sideX, listTop, sideWidth, createY - Theme.GAP - listTop, client, () -> state.source, new SourceActions()));
        sourceList.scrollTo(state.sourceScroll);
        addRenderableWidget(ThemedButton.text(Theme.translate("playlist.create"), sideWidth, () -> createPlaylist(List.of())).flat().at(sideX, createY));

        int x = panelX + SIDE_BAR + Theme.GAP;
        int width = panelX + panelWidth - Theme.GAP - x;
        ThemedTextField search = new ThemedTextField(x, listTop, width - SORT_WIDTH - Theme.GAP, Theme.translate("search"), 100, () -> { });
        search.setValue(state.search);
        search.setResponder(text -> state.search = text);
        addRenderableWidget(search);
        sortButton = addRenderableWidget(ThemedButton.text(() -> Theme.translate("sort." + lowerName(state.sort)), SORT_WIDTH, this::changeSort)
                .withHint(Theme.translate("sort.tooltip")).at(x + width - SORT_WIDTH, listTop));
        lookButton = addRenderableWidget(ThemedButton.text(Theme.translate("playlist.look.short"), SORT_WIDTH,
                        () -> client.playlists().find(state.source.playlistId()).ifPresent(this::changeLook))
                .withHint(Theme.translate("playlist.look.tooltip")).at(x + width - SORT_WIDTH, listTop));
        int tracksY = listTop + Theme.CONTROL_HEIGHT + Theme.GAP;
        trackList = addRenderableWidget(new TrackList(x, tracksY, width, listBottom - tracksY, client, new TrackActions()));
        shown = null;
        updateTracks();
        updateStatus();
        trackList.scrollTo(state.trackScroll);
    }

    private void buildLinkTab() {
        int downloadX = right - Theme.CONTROL_HEIGHT;
        int settingsX = downloadX - Theme.GAP - Theme.CONTROL_HEIGHT;
        linkField = new ThemedTextField(left, top, settingsX - Theme.GAP - left, Theme.translate("link"), 2048, this::submitLink);
        linkField.setValue(state.link);
        linkField.setResponder(text -> {
            state.link = text;
            linkInvalid = false;
        });
        addRenderableWidget(linkField);
        addRenderableWidget(ThemedButton.icon(
                () -> isDownloading() ? Icon.CLOSE : Icon.DOWNLOAD,
                () -> Theme.translate(isDownloading() ? "download.cancel" : "download.start"),
                () -> {
                    if (isDownloading()) client.downloads().cancel();
                    else submitLink();
                }).primary().at(downloadX, top));
        addRenderableWidget(ThemedButton.icon(Icon.SETTINGS, Theme.translate("settings.import"),
                () -> minecraft.setScreen(new SettingsScreen(this, client, SettingsScreen.Tab.IMPORT))).solid().at(settingsX, top));
    }

    // ---- library ----

    private void updateTracks() {
        int durations = state.sort == SortOrder.DURATION ? client.durations().loadedCount() : 0;
        ListContents wanted = new ListContents(client.revision(), state.source, state.sort, state.search, durations);
        if (wanted.equals(shown)) return;
        if (state.source.kind() == Kind.PLAYLIST && client.playlists().find(state.source.playlistId()).isEmpty()) {
            state.source = TrackSource.ALL;
        }
        boolean durationsChanged = shown != null && shown.knownDurations != durations;
        shown = new ListContents(wanted.revision, state.source, wanted.sort, wanted.search, durations);
        sortButton.visible = state.source.kind() != Kind.PLAYLIST;
        lookButton.visible = !sortButton.visible;

        List<Track> all = client.tracks(state.source);
        String query = state.search.strip().toLowerCase(Locale.ROOT);
        List<Track> matching = all.stream().filter(track -> track.title().toLowerCase(Locale.ROOT).contains(query)).toList();
        trackList.setRows(matching, Theme.translate(all.isEmpty() ? "empty." + lowerName(state.source.kind()) : "nothing_found"));
        // The queue has to follow the order on the screen.
        if (durationsChanged) client.updateQueue();
    }

    private void changeSort() {
        state.sort = state.sort.next();
        client.updateQueue();
    }

    private void openSource(TrackSource source) {
        state.source = source;
        trackList.scrollTo(0);
    }

    /** @param tracks keys of the tracks to put into the new playlist */
    private void createPlaylist(List<String> tracks) {
        minecraft.setScreen(new TextInputScreen(this, Theme.translate("playlist.new"), "", name -> {
            Playlist created = client.playlists().create(name, tracks);
            if (tracks.isEmpty()) state.source = TrackSource.of(created);
        }));
    }

    private void changeLook(Playlist playlist) {
        minecraft.setScreen(new PlaylistLookScreen(this, client, playlist));
    }

    private final class SourceActions implements SourceList.Actions {
        @Override
        public void open(TrackSource source) {
            openSource(source);
        }

        @Override
        public void openMenu(Playlist playlist, int x, int y) {
            PlayerScreen screen = PlayerScreen.this;
            PlayerScreen.this.openMenu(x, y, List.of(
                    new ContextMenu.Item(Theme.translate("playlist.look"), () -> changeLook(playlist)),
                    new ContextMenu.Item(Theme.translate("situation.choose"), () -> openSituationMenu(MusicChoice.of(TrackSource.of(playlist)), x, y)),
                    new ContextMenu.Item(Theme.translate("rename"), () -> minecraft.setScreen(new TextInputScreen(screen,
                            Theme.translate("playlist.rename"), playlist.name(), name -> client.playlists().find(playlist.id())
                            .ifPresent(current -> client.playlists().update(current.withName(name)))))),
                    new ContextMenu.Item(Theme.translate("playlist.delete"), () -> minecraft.setScreen(new QuestionScreen(screen,
                            Theme.translate("playlist.delete"), Theme.translate("playlist.delete.question", playlist.name()),
                            Theme.translate("delete"), () -> client.playlists().delete(playlist.id()))), true)));
        }
    }

    private final class TrackActions implements TrackList.Actions {
        @Override
        public void play(Track track) {
            client.play(track, state.source);
        }

        @Override
        public boolean canMove() {
            return state.source.kind() == Kind.PLAYLIST && state.search.isBlank();
        }

        @Override
        public void move(Track track, Track before) {
            client.playlists().find(state.source.playlistId()).ifPresent(playlist ->
                    client.playlists().update(playlist.withMoved(track.key(), before == null ? null : before.key())));
        }

        @Override
        public void openMenu(Track track, int x, int y) {
            boolean own = client.library().tracks().stream().anyMatch(track::is);
            List<ContextMenu.Item> items = new ArrayList<>();
            items.add(new ContextMenu.Item(Theme.translate("play"), () -> play(track)));
            items.add(new ContextMenu.Item(Theme.translate("track.play_next"), () -> {
                player.playNext(track);
                tell(Theme.translate("track.play_next.done", track.title()));
            }));
            items.add(new ContextMenu.Item(Theme.translate("track.play_later"), () -> {
                player.playLater(track);
                tell(Theme.translate("track.play_later.done", track.title()));
            }));
            items.add(new ContextMenu.Item(Theme.translate("track.add_to_playlist"), () -> openPlaylistMenu(track, x, y)));
            client.playlists().find(state.source.playlistId()).ifPresent(playlist -> items.add(new ContextMenu.Item(
                    Theme.translate("track.remove_from_playlist"), () -> client.playlists().update(playlist.without(track.key())))));
            items.add(new ContextMenu.Item(Theme.translate("situation.choose"), () -> openSituationMenu(MusicChoice.of(track.key()), x, y)));
            // The files of the game must stay as they are.
            if (own) {
                items.add(new ContextMenu.Item(Theme.translate("rename"), () -> minecraft.setScreen(new TextInputScreen(PlayerScreen.this,
                        Theme.translate("track.rename"), track.title(), title -> client.library().rename(track, title)))));
                items.add(new ContextMenu.Item(Theme.translate("track.delete"), () -> askToDelete(track), true));
            }
            PlayerScreen.this.openMenu(x, y, items);
        }
    }

    private void openPlaylistMenu(Track track, int x, int y) {
        List<ContextMenu.Item> items = new ArrayList<>();
        items.add(new ContextMenu.Item(Theme.translate("playlist.create"), () -> createPlaylist(List.of(track.key()))));
        if (!client.playlists().isFavorite(track.key())) {
            items.add(new ContextMenu.Item(Theme.translate("source.favorites"), () -> client.playlists().toggleFavorite(track.key())));
        }
        for (Playlist playlist : client.playlists().all()) {
            if (playlist.tracks().contains(track.key())) continue;
            items.add(new ContextMenu.Item(Component.literal(playlist.name()),
                    () -> client.playlists().update(playlist.with(List.of(track.key())))));
        }
        openMenu(x, y, items);
    }

    /** Lets the user choose where this music plays by itself. */
    private void openSituationMenu(MusicChoice choice, int x, int y) {
        openMenu(x, y, Arrays.stream(Situation.values()).map(situation -> {
            boolean chosen = MusicConfig.musicOf(situation).equals(choice);
            Component name = SituationList.nameOf(situation);
            return new ContextMenu.Item(chosen ? Component.literal("✔ ").append(name) : name,
                    () -> MusicConfig.setMusic(situation, chosen ? MusicChoice.NOTHING : choice));
        }).toList());
    }

    private void askToDelete(Track track) {
        List<Path> files = client.library().filesOf(track);
        String names = files.stream().map(file -> file.getFileName().toString()).collect(Collectors.joining("\n"));
        minecraft.setScreen(new QuestionScreen(this, Theme.translate("track.delete"), Theme.translate("track.delete.question", names),
                Theme.translate("delete"), () -> {
                    // Windows does not delete files that are being read.
                    if (player.current().filter(track::is).isPresent()) player.stop();
                    client.playlists().forget(track.key());
                    client.library().delete(track, files);
                }));
    }

    // ---- dropped files ----

    /** Adds music to the library and to the playlist that is open. */
    @Override
    public void onFilesDrop(List<Path> files) {
        String playlistId = state.linkTab ? "" : state.source.playlistId();
        if (state.linkTab) {
            state.linkTab = false;
            rebuildWidgets();
        }
        client.library().add(files).thenAcceptAsync(keys -> {
            client.playlists().find(playlistId).ifPresent(playlist -> client.playlists().update(playlist.with(keys)));
            tell(keys.isEmpty() ? Theme.translate("drop.nothing") : Theme.translate("drop.done", keys.size()));
        }, minecraft);
    }

    private void tell(Component text) {
        notice = text;
        noticeTicks = NOTICE_TICKS;
    }

    // ---- links ----

    private void submitLink() {
        if (state.link.isBlank()) return;
        Optional<MediaLink> link = MediaLink.parse(state.link);
        linkInvalid = link.isEmpty();
        if (linkInvalid) return;
        Set<ExternalTool> missing = client.downloads().missingTools(link.get());
        if (missing.isEmpty()) startDownload(link.get());
        else askToInstall(missing, "tools.question", () -> startDownload(link.get()));
    }

    private void startDownload(MediaLink link) {
        client.downloads().start(link, MusicConfig.importOptions());
        state.link = "";
        if (linkField != null) linkField.setValue("");
    }

    private boolean isDownloading() {
        return client.downloads().status().phase().isRunning();
    }

    private void askToInstall(Set<ExternalTool> tools, String question, Runnable onAccept) {
        String names = tools.stream().map(ExternalTool::executable).collect(Collectors.joining(", "));
        minecraft.setScreen(new QuestionScreen(this, Theme.translate("tools.title"),
                Theme.translate(question, names, client.library().paths().tools().toString()), Theme.translate("tools.accept"), onAccept));
    }

    /** Makes files of other formats playable. */
    private void convertFiles() {
        if (client.converter().status().phase().isRunning()) return;
        List<Path> files = client.converter().pending(client.library().convertible());
        if (files.isEmpty()) return;
        if (!client.converter().needsInstallation()) {
            client.converter().start(files);
        } else if (!state.askedToConvert) {
            state.askedToConvert = true;
            askToInstall(Set.of(ExternalTool.FFMPEG), "tools.question.convert", () -> client.converter().start(files));
        }
    }

    // ---- life cycle ----

    @Override
    public void tick() {
        if (notice != null && --noticeTicks <= 0) notice = null;
        if (trackList != null) {
            updateTracks();
            updateStatus();
        }
        convertFiles();
        if (MusicConfig.IMPORT_ASK.get()) {
            client.downloads().foundPlaylist().ifPresent(playlist -> minecraft.setScreen(new ImportScreen(this, client, playlist)));
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == InputConstants.KEY_ESCAPE && trackList != null && trackList.cancelMove()) return true;
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    protected void repositionElements() {
        rememberScroll();
        super.repositionElements();
    }

    @Override
    protected void rebuildWidgets() {
        rememberScroll();
        super.rebuildWidgets();
    }

    @Override
    public void removed() {
        rememberScroll();
        MusicConfig.flush();
    }

    private void rememberScroll() {
        if (trackList != null) state.trackScroll = trackList.scroll();
        if (sourceList != null) state.sourceScroll = sourceList.scroll();
    }

    // ---- status ----

    /** Something the user should know about the library, usually nothing. */
    private Component status() {
        DownloadStatus conversion = client.converter().status();
        if (notice != null) return notice;
        if (player.failedTrack().isPresent()) return Theme.translate("playback_failed", player.failedTrack().get().title());
        if (!conversion.phase().isRunning() && conversion.phase() != Phase.FAILED) return null;
        return Component.empty().append(StatusText.of(conversion)).append(" " + StatusText.subject(conversion));
    }

    /** The list gives up its last row while there is something to tell. */
    private void updateStatus() {
        int height = barY - Theme.GAP - trackList.getY() - (status() == null ? 0 : STATUS_HEIGHT);
        if (trackList.getHeight() == height) return;
        trackList.setHeight(height);
        trackList.scrollTo(trackList.scroll());
    }

    // ---- drawing ----

    @Override
    protected void renderPanel(GuiGraphics graphics) {
        super.renderPanel(graphics);
        int inner = panelX + 1;
        int bodyY = panelY + Theme.HEADER_HEIGHT + 1;
        if (!state.linkTab) graphics.fill(inner, bodyY, panelX + SIDE_BAR, barY, Theme.inset());
        graphics.fill(inner, barY, panelX + panelWidth - 1, panelY + panelHeight - 1, Theme.inset());
        NowPlaying.drawGlow(graphics, client, player.current().orElse(null), inner, barY, panelWidth - 2, PLAYER_BAR - 1);
        Theme.horizontalLine(graphics, inner, barY, panelWidth - 2);
        Theme.frame(graphics, panelX, panelY, panelWidth, panelHeight);
    }

    @Override
    protected void renderContent(GuiGraphics graphics, int mouseX, int mouseY) {
        if (state.linkTab) {
            renderDownload(graphics);
            return;
        }
        Component status = status();
        if (status == null) return;
        int color = notice != null ? Theme.accent() : player.failedTrack().isPresent() ? Theme.DANGER
                : StatusText.color(client.converter().status());
        Theme.text(graphics, status, trackList.getX() + Theme.GAP, barY - Theme.GAP - Theme.TEXT_HEIGHT, trackList.getWidth() - 2 * Theme.GAP, color);
    }

    private void renderDownload(GuiGraphics graphics) {
        DownloadStatus download = client.downloads().status();
        int width = contentWidth();
        int y = top + Theme.CONTROL_HEIGHT + Theme.PADDING;
        if (linkInvalid) {
            renderLines(graphics, Theme.translate("link_invalid"), y, width, Theme.DANGER);
        } else if (download.phase() == Phase.IDLE) {
            renderLines(graphics, Theme.translate("link.hint"), y, width, Theme.textMuted());
        } else {
            if (download.batch() != null && !download.batch().name().isEmpty()) {
                Theme.text(graphics, download.batch().name(), left, y, width, Theme.text());
                y += LINE_HEIGHT;
            }
            String subject = StatusText.subject(download);
            if (!subject.isEmpty()) {
                Theme.text(graphics, subject, left, y, width, Theme.text());
                y += LINE_HEIGHT;
            }
            if (download.phase().isRunning()) {
                Theme.progressBar(graphics, left, y + 3, width, 2, download.totalFraction());
                y += LINE_HEIGHT;
            }
            y = renderLines(graphics, StatusText.of(download), y, width, StatusText.color(download));
            if (download.batch() == null || download.batch().failed().isEmpty()) return;
            String failed = String.join("; ", download.batch().failed());
            renderLines(graphics, Theme.translate("download.failed_tracks", failed), y, width, Theme.textMuted());
        }
    }

    /** Returns where the next line belongs. */
    private int renderLines(GuiGraphics graphics, Component text, int y, int width, int color) {
        for (FormattedCharSequence line : font.split(text, width)) {
            if (y + LINE_HEIGHT > barY) return y;
            graphics.drawString(font, line, left, y, color, false);
            y += LINE_HEIGHT;
        }
        return y;
    }

    private static String lowerName(Enum<?> constant) {
        return constant.name().toLowerCase(Locale.ROOT);
    }
}
