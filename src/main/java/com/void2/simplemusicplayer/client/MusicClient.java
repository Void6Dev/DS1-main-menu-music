package com.void2.simplemusicplayer.client;

import com.void2.simplemusicplayer.SimpleMusicPlayer;
import com.void2.simplemusicplayer.audio.AudioDecoder;
import com.void2.simplemusicplayer.audio.AudioFileType;
import com.void2.simplemusicplayer.audio.Loudness;
import com.void2.simplemusicplayer.audio.OpenAlOutput;
import com.void2.simplemusicplayer.audio.WaveformReader;
import com.void2.simplemusicplayer.client.gui.PlayerScreen;
import com.void2.simplemusicplayer.client.gui.Theme;
import com.void2.simplemusicplayer.client.gui.Pictures;
import com.void2.simplemusicplayer.client.gui.overlay.Overlays;
import com.void2.simplemusicplayer.config.MusicChoice;
import com.void2.simplemusicplayer.config.MusicConfig;
import com.void2.simplemusicplayer.config.Situation;
import com.void2.simplemusicplayer.download.DownloadService;
import com.void2.simplemusicplayer.download.FileConverter;
import com.void2.simplemusicplayer.download.RemotePlaylist;
import com.void2.simplemusicplayer.download.RemoteTrack;
import com.void2.simplemusicplayer.download.ToolManager;
import com.void2.simplemusicplayer.library.GameMusic;
import com.void2.simplemusicplayer.library.LoudnessStore;
import com.void2.simplemusicplayer.library.MusicPaths;
import com.void2.simplemusicplayer.library.Playlist;
import com.void2.simplemusicplayer.library.PlaylistStore;
import com.void2.simplemusicplayer.library.SquarePicture;
import com.void2.simplemusicplayer.library.Track;
import com.void2.simplemusicplayer.library.TrackCache;
import com.void2.simplemusicplayer.library.TrackLibrary;
import com.void2.simplemusicplayer.library.TrackSource;
import com.void2.simplemusicplayer.player.BackgroundMusic;
import com.void2.simplemusicplayer.player.JukeboxPause;
import com.void2.simplemusicplayer.player.MusicPlayer;
import com.void2.simplemusicplayer.player.PlayerState;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.client.event.SelectMusicEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.GameShuttingDownEvent;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Creates the parts of the mod, connects them to each other and to the game. Screens get everything from here. Must be
 * used from the main thread.
 */
public final class MusicClient {
    private static final int WAVEFORM_BARS = 512;
    private static final float FADE_OUT_SECONDS = 5f;

    private final Minecraft minecraft;
    /** Runs one task after another, so changes of the same file never overlap. */
    private final ExecutorService files = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().name("music-files").daemon().factory());
    /** Reads covers, durations and waveforms. */
    private final ExecutorService media = Executors.newFixedThreadPool(2,
            Thread.ofPlatform().name("music-media-", 0).daemon().priority(Thread.MIN_PRIORITY).factory());
    private final BrowseState browseState = new BrowseState();
    private final PlaylistStore playlists;
    private final TrackLibrary library;
    private final TrackCache<Double> durations = new TrackCache<>(media, 20_000, MusicClient::readDuration);
    private final TrackCache<float[]> waveforms = new TrackCache<>(media, 16, track -> WaveformReader.read(track.file(), WAVEFORM_BARS));
    private final TrackCache<Loudness> loudness;
    /** The tracks behind the choices of the user; forgotten after every change of the library or a playlist. */
    private final Map<MusicChoice, List<Track>> choiceTracks = new HashMap<>();
    private final Pictures covers;
    private final Pictures playlistIcons;
    private final StateSaver stateSaver;
    private final MusicPlayer player;
    private final BackgroundMusic backgroundMusic;
    private final SituationMusic situationMusic;
    private final WorldWatcher world;
    private final JukeboxPause jukeboxPause;
    private final DownloadService downloads;
    private final FileConverter converter;
    private final Overlays overlays;

    private int revision;
    private boolean libraryLoaded;
    private boolean resumeDecided;

    private MusicClient(Minecraft minecraft) {
        this.minecraft = minecraft;
        MusicPaths paths = new MusicPaths(minecraft.gameDirectory.toPath().toAbsolutePath().normalize().resolve(SimpleMusicPlayer.MODID));
        GameMusic gameMusic = Objects.requireNonNullElseGet(GameAssets.music(), () -> new GameMusic(paths.root(), "unknown"));
        playlists = new PlaylistStore(paths, files, System::currentTimeMillis);
        library = new TrackLibrary(paths, gameMusic, files, minecraft);
        loudness = new TrackCache<>(media, 20_000, new LoudnessStore(paths.loudnessFile())::get);
        covers = new Pictures(minecraft, media, () -> MusicConfig.IMPORT_COVERS.get().size(), library::extractCover);
        playlistIcons = new Pictures(minecraft, media, () -> 0, icon -> { });

        PlayerState saved = PlayerState.read(paths.stateFile());
        stateSaver = new StateSaver(paths.stateFile(), files, saved);
        player = new MusicPlayer(new OpenAlOutput(() -> minecraft.options.soundDevice().get()), minecraft,
                saved.settings(), stateSaver::requestSave);
        player.setTrackGains(this::gainOf);
        backgroundMusic = new BackgroundMusic(player, FADE_OUT_SECONDS);
        world = new WorldWatcher(minecraft);
        situationMusic = new SituationMusic(world::fits, this::choiceFor, this::tracks);
        jukeboxPause = new JukeboxPause(player);

        ToolManager tools = new ToolManager(paths.tools(), MusicConfig::toolPath);
        downloads = new DownloadService(paths, tools, new DownloadListener());
        converter = new FileConverter(tools, library);
        overlays = new Overlays(this);
    }

    public static MusicClient start(Minecraft minecraft) {
        MusicClient client = new MusicClient(minecraft);
        client.library.onChanged(client::updateQueue);
        client.playlists.onChanged(client::updateQueue);
        client.library.refresh().thenRunAsync(() -> client.libraryLoaded = true, minecraft);

        IEventBus gameBus = NeoForge.EVENT_BUS;
        gameBus.addListener(ClientTickEvent.Post.class, event -> client.tick());
        gameBus.addListener(SelectMusicEvent.class, client::silenceVanillaMusic);
        gameBus.addListener(GameShuttingDownEvent.class, event -> client.close());
        gameBus.addListener(RenderTooltipEvent.Color.class, Theme::styleTooltip);
        Keybind.listen(gameBus, client);
        MenuButtons.listen(gameBus, client);
        client.overlays.listen(gameBus);
        return client;
    }

    // ---- parts ----

    public BrowseState browseState() {
        return browseState;
    }

    public TrackLibrary library() {
        return library;
    }

    public PlaylistStore playlists() {
        return playlists;
    }

    /** Length of tracks in seconds. */
    public TrackCache<Double> durations() {
        return durations;
    }

    public TrackCache<float[]> waveforms() {
        return waveforms;
    }

    public Pictures covers() {
        return covers;
    }

    public Pictures playlistIcons() {
        return playlistIcons;
    }

    public MusicPlayer player() {
        return player;
    }

    public DownloadService downloads() {
        return downloads;
    }

    public FileConverter converter() {
        return converter;
    }

    /** False if the user has switched the whole mod off. */
    public boolean isEnabled() {
        return MusicConfig.ENABLED.get();
    }

    // ---- lists of tracks ----

    /** Grows with every change of the library or the playlists; tells screens when to look again. */
    public int revision() {
        return revision;
    }

    /** Tracks of {@code source} in the order the user wants to see and hear them. */
    public List<Track> tracks(TrackSource source) {
        List<Track> tracks = playlists.tracks(source, library);
        if (source.kind() == TrackSource.Kind.PLAYLIST) return tracks;

        Comparator<Track> order = Comparator.comparing(Track::title, String.CASE_INSENSITIVE_ORDER);
        order = switch (browseState.sort) {
            case TITLE -> order;
            case TITLE_REVERSED -> order.reversed();
            // Unknown durations go last.
            // The time tells little about the music of the game, which all came at once.
            case NEWEST -> Comparator.comparingLong(Track::added).reversed().thenComparing(order);
            case DURATION -> Comparator.<Track, Double>comparing(track -> durations.get(track).orElse(Double.MAX_VALUE)).thenComparing(order);
        };
        if (source.kind() == TrackSource.Kind.ALL) {
            order = Comparator.<Track, Boolean>comparing(track -> !playlists.isFavorite(track.key())).thenComparing(order);
        }
        List<Track> sorted = new ArrayList<>(tracks);
        sorted.sort(order);
        return sorted;
    }

    /** Tracks that are played for a choice of the user; empty if nothing is chosen or it no longer exists. */
    public List<Track> tracks(MusicChoice choice) {
        return choiceTracks.computeIfAbsent(choice, chosen -> chosen.source() != null
                ? playlists.tracks(chosen.source(), library)
                : library.find(chosen.track()).map(List::of).orElse(List.of()));
    }

    public void play(Track track, TrackSource source) {
        player.play(track, source, tracks(source));
    }

    /** Follows changes of the library, the playlists and the sort order without interrupting the music. */
    public void updateQueue() {
        revision++;
        choiceTracks.clear();
        TrackSource source = player.queueSource();
        boolean deleted = source.kind() == TrackSource.Kind.PLAYLIST && playlists.find(source.playlistId()).isEmpty();
        if (deleted) source = TrackSource.ALL;
        player.setQueue(source, tracks(source));
        player.refreshTracks(track -> library.find(track.key()));
    }

    public Component nameOf(TrackSource source) {
        return switch (source.kind()) {
            case ALL -> Theme.translate("source.all");
            case FAVORITES -> Theme.translate("source.favorites");
            case GAME_MUSIC -> Theme.translate("source.game_music");
            case PLAYLIST -> Component.literal(playlists.find(source.playlistId()).map(Playlist::name).orElse(""));
        };
    }

    /** What to write beside a situation. */
    public Component nameOf(MusicChoice choice) {
        if (choice.isNothing()) return Theme.translate("situation.nothing");
        if (choice.source() != null) {
            boolean deleted = choice.source().kind() == TrackSource.Kind.PLAYLIST && playlists.find(choice.source().playlistId()).isEmpty();
            return deleted ? Theme.translate("situation.missing", choice.source().playlistId()) : nameOf(choice.source());
        }
        return library.find(choice.track()).map(track -> (Component) Component.literal(track.title()))
                .orElseGet(() -> Theme.translate("situation.missing", choice.track()));
    }

    public int colorOf(TrackSource source) {
        return switch (source.kind()) {
            case ALL -> Theme.accent();
            case FAVORITES -> Theme.FAVORITES_LIST;
            case GAME_MUSIC -> Theme.GAME_MUSIC_LIST;
            case PLAYLIST -> playlists.find(source.playlistId()).map(Playlist::color).filter(color -> !color.isEmpty())
                    .map(MusicConfig::parseColor).orElse(Theme.accent());
        };
    }

    // ---- playlists ----

    /**
     * Turns any picture into a playlist icon.
     *
     * @return name of the new file in the icon folder; fails if the file is not a picture
     */
    public CompletableFuture<String> addPlaylistIcon(Path picture) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                Path folder = library.paths().playlistIcons();
                String name = MusicPaths.baseName(picture);
                Path icon = folder.resolve(name + ".png");
                for (int number = 2; Files.exists(icon); number++) icon = folder.resolve(name + " " + number + ".png");
                SquarePicture.save(picture, icon, Pictures.MAX_SIZE);
                return icon.getFileName().toString();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }, files);
    }

    /** Saves imported tracks as a playlist. If the user already has one of the same name, it gets the new tracks. */
    private Playlist savePlaylist(String name, List<String> tracks, String icon) {
        Playlist playlist = findByName(name).map(existing -> existing.with(tracks)).orElseGet(() -> playlists.create(name, tracks));
        if (playlist.icon().isEmpty()) playlist = playlist.withLook(playlist.color(), icon);
        playlists.update(playlist);
        return playlist;
    }

    /** The playlist an import with this name would add to. */
    public Optional<Playlist> findByName(String name) {
        return playlists.all().stream().filter(playlist -> playlist.name().equalsIgnoreCase(name.strip())).findFirst();
    }

    // ---- volume ----

    private double gainOf(Track track) {
        if (!MusicConfig.LEVEL_VOLUME.get()) return 1;
        return loudness.get(track).map(Loudness::gain).orElse(Loudness.UNKNOWN_GAIN);
    }

    // ---- situations ----

    /** The situation the background music belongs to; empty while something else or nothing plays. */
    public Optional<Situation> situation() {
        return player.isPlayingBackground() ? situationMusic.current() : Optional.empty();
    }

    private MusicChoice choiceFor(Situation situation) {
        if (situation == Situation.MENU && !MusicConfig.PLAY_MENU_TRACK.get()) return MusicChoice.NOTHING;
        return MusicConfig.musicOf(situation);
    }

    private void updateBackgroundMusic() {
        // The first start waits for the loading screen, but a later resource reload must not interrupt the music.
        if (!resumeDecided || minecraft.getOverlay() != null && !player.isActive()) return;
        boolean record = MusicConfig.PAUSE_FOR_JUKEBOX.get() && world.isRecordHeard();
        jukeboxPause.tick(record);
        // Nothing may start while the record plays.
        if (!record) backgroundMusic.tick(situationMusic.tick());
    }

    // ---- game ----

    /** Opens the player, or closes it if it is already open. */
    public void togglePlayerScreen() {
        if (minecraft.screen instanceof PlayerScreen open) {
            open.onClose();
        } else {
            minecraft.setScreen(new PlayerScreen(minecraft.screen, this));
        }
    }

    private void tick() {
        if (isEnabled()) {
            float level = 1f;
            if (MusicConfig.RESPECT_GAME_VOLUME.get()) {
                level = minecraft.options.getSoundSourceVolume(SoundSource.MASTER) * minecraft.options.getSoundSourceVolume(SoundSource.MUSIC);
            }
            player.setOutputLevel(level);
            player.setCrossfade(MusicConfig.CROSSFADE.get().seconds());
            resumeLastTrack();
            updateBackgroundMusic();
            player.updateTrackGain();
            // Measured in advance, the next track has the right volume from its first second.
            if (player.isActive()) player.upcoming().ifPresent(this::gainOf);
        } else if (player.isActive()) {
            player.stop();
        }
        stateSaver.tick(player);
    }

    private void resumeLastTrack() {
        if (resumeDecided || !libraryLoaded || minecraft.getOverlay() != null) return;
        resumeDecided = true;
        PlayerState last = stateSaver.state();
        if (!MusicConfig.RESUME_ON_LAUNCH.get() || last.lastTrack().isEmpty() || player.isActive()) return;
        findByPath(last.lastTrack()).ifPresent(track -> {
            boolean own = library.tracks().contains(track);
            TrackSource source = own ? TrackSource.ALL : TrackSource.GAME_MUSIC;
            player.setQueue(source, tracks(source));
            player.play(track, last.lastPosition());
        });
    }

    private Optional<Track> findByPath(String path) {
        try {
            return library.find(Path.of(path));
        } catch (InvalidPathException e) {
            return Optional.empty();
        }
    }

    private void silenceVanillaMusic(SelectMusicEvent event) {
        if (player.isActive()) event.overrideMusic(null);
    }

    private static double readDuration(Track track) throws IOException {
        try (AudioDecoder decoder = AudioFileType.openFile(track.file())) {
            return decoder.durationSeconds();
        }
    }

    private void close() {
        MusicConfig.flush();
        stateSaver.saveNow(player);
        downloads.close();
        converter.close();
        player.close();
        media.shutdownNow();
        // Changes the user has made just before leaving still have to reach the disk.
        files.shutdown();
        try {
            if (!files.awaitTermination(3, TimeUnit.SECONDS)) files.shutdownNow();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Called on the download thread. */
    private final class DownloadListener implements DownloadService.Listener {
        @Override
        public void onTrack(Path file) {
            library.refresh().thenRunAsync(() -> {
                if (MusicConfig.IMPORT_PLAY.get()) library.find(file).ifPresent(track -> play(track, TrackSource.ALL));
            }, minecraft);
        }

        @Override
        public void onPlaylistFound(RemotePlaylist playlist) {
            // Otherwise the player shows the tracks as soon as it is open.
            if (MusicConfig.IMPORT_ASK.get()) return;
            List<RemoteTrack> tracks = playlist.tracks().stream().filter(MusicConfig.IMPORT_MAX_LENGTH.get()::allows).toList();
            downloads.importTracks(playlist, tracks, playlist.name(), MusicConfig.importOptions());
        }

        @Override
        public void onPlaylist(String name, List<Path> saved, String icon) {
            library.refresh().thenRunAsync(() -> {
                if (!MusicConfig.IMPORT_PLAYLIST.get()) return;
                List<String> keys = saved.stream().map(library::find).flatMap(Optional::stream).map(Track::key).toList();
                browseState.source = TrackSource.of(savePlaylist(name, keys, icon));
            }, minecraft);
        }
    }
}
