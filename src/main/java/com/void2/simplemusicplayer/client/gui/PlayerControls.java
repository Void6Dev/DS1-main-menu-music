package com.void2.simplemusicplayer.client.gui;

import com.void2.simplemusicplayer.audio.PlaybackSnapshot.State;
import com.void2.simplemusicplayer.client.MusicClient;
import com.void2.simplemusicplayer.client.gui.widget.ThemedButton;
import com.void2.simplemusicplayer.client.gui.widget.ThemedSlider;
import com.void2.simplemusicplayer.library.Track;
import com.void2.simplemusicplayer.player.MusicPlayer;
import com.void2.simplemusicplayer.player.RepeatMode;
import net.minecraft.client.gui.components.AbstractWidget;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** Rows of buttons that look and work the same in the player and in the pause menu. */
final class PlayerControls {
    private PlayerControls() {}

    /** Shuffle, previous, play, next, repeat, in this order. */
    static List<ThemedButton> transport(MusicPlayer player) {
        return List.of(
                ThemedButton.icon(() -> Icon.SHUFFLE,
                        () -> Theme.translate(player.settings().shuffle() ? "shuffle.on" : "shuffle.off"), player::toggleShuffle)
                        .highlightedWhen(() -> player.settings().shuffle()),
                ThemedButton.icon(Icon.PREVIOUS, Theme.translate("previous"), player::previous),
                ThemedButton.icon(() -> player.state() == State.PLAYING ? Icon.PAUSE : Icon.PLAY,
                        () -> Theme.translate(player.state() == State.PLAYING ? "pause" : "play"), player::togglePlay)
                        .primary(),
                ThemedButton.icon(Icon.NEXT, Theme.translate("next"), player::next),
                ThemedButton.icon(() -> player.settings().repeat() == RepeatMode.ONE ? Icon.REPEAT_ONE : Icon.REPEAT,
                        () -> Theme.translate("repeat." + player.settings().repeat().name().toLowerCase(Locale.ROOT)), player::cycleRepeat)
                        .highlightedWhen(() -> player.settings().repeat() != RepeatMode.OFF));
    }

    static ThemedButton stop(MusicPlayer player) {
        return ThemedButton.icon(Icon.STOP, Theme.translate("stop"), player::stop).enabledWhen(player::isActive);
    }

    /** Adds the current track to the favorites or removes it. */
    static ThemedButton favorite(MusicClient client) {
        return ThemedButton.icon(() -> isFavorite(client) ? Icon.STAR_ON : Icon.STAR,
                () -> Theme.translate(isFavorite(client) ? "favorite.remove" : "favorite.add"),
                () -> client.player().current().map(Track::key).ifPresent(client.playlists()::toggleFavorite))
                .enabledWhen(() -> client.player().current().isPresent())
                .highlightedWhen(() -> isFavorite(client)).highlightColor(Theme.FAVORITE);
    }

    private static boolean isFavorite(MusicClient client) {
        return client.player().current().map(Track::key).filter(client.playlists()::isFavorite).isPresent();
    }

    static void addRow(Consumer<AbstractWidget> target, int x, int y, List<ThemedButton> buttons) {
        for (int i = 0; i < buttons.size(); i++) target.accept(buttons.get(i).at(x + i * Theme.CONTROL_HEIGHT, y));
    }

    static int rowWidth(List<ThemedButton> buttons) {
        return buttons.size() * Theme.CONTROL_HEIGHT;
    }

    static void addVolume(Consumer<AbstractWidget> target, int x, int y, int width, MusicPlayer player) {
        target.accept(ThemedButton.mute(player).at(x, y));
        int sliderX = x + Theme.CONTROL_HEIGHT + 1;
        target.accept(ThemedSlider.volume(sliderX, y, x + width - sliderX, player));
    }
}
