package com.void2.simplemusicplayer.client.gui.overlay;

import com.void2.simplemusicplayer.audio.PlaybackSnapshot;
import com.void2.simplemusicplayer.audio.PlaybackSnapshot.State;
import com.void2.simplemusicplayer.client.Keybind;
import com.void2.simplemusicplayer.client.MusicClient;
import com.void2.simplemusicplayer.client.gui.Icon;
import com.void2.simplemusicplayer.client.gui.Theme;
import com.void2.simplemusicplayer.client.gui.widget.NowPlaying;
import com.void2.simplemusicplayer.config.MusicConfig;
import com.void2.simplemusicplayer.platform.Canvas;
import com.void2.simplemusicplayer.player.MusicPlayer;

/** Shown while its key is held: what plays now and, beside each control, the key it belongs to. */
final class QuickHud {
    private static final int WIDTH = 164;
    private static final int PADDING = 5;
    private static final int COVER_SIZE = 24;
    private static final int LINE_HEIGHT = 12;
    private static final int BAR_HEIGHT = 2;
    private static final int MAX_KEY_WIDTH = 40;
    private static final int HEIGHT = 2 * PADDING + COVER_SIZE + 3 * (LINE_HEIGHT + Theme.GAP);

    private QuickHud() {}

    static void render(Canvas canvas, MusicClient client) {
        MusicPlayer player = client.player();
        int x = MusicConfig.TOAST_POSITION.get().x(canvas.width(), WIDTH, Theme.GAP);
        int y = MusicConfig.TOAST_POSITION.get().y(canvas.height(), HEIGHT, Theme.GAP);
        int left = x + PADDING;
        int right = x + WIDTH - PADDING;
        Theme.panel(canvas, x, y, WIDTH, HEIGHT);
        NowPlaying.drawGlow(canvas, client, player.current().orElse(null), x + 1, y + 2, WIDTH - 2, HEIGHT - 4);

        int rowY = y + PADDING;
        NowPlaying.render(canvas, client, left, rowY, right - left, COVER_SIZE);

        rowY += COVER_SIZE + Theme.GAP;
        PlaybackSnapshot progress = player.progress();
        String played = Theme.formatTime(progress.currentPositionSeconds());
        String total = Theme.formatTime(progress.durationSeconds());
        int textY = Theme.centerText(rowY, LINE_HEIGHT);
        int totalX = right - Theme.font().width(total);
        Theme.text(canvas, played, left, textY, WIDTH, Theme.textMuted());
        Theme.text(canvas, total, totalX, textY, WIDTH, Theme.textMuted());
        renderBar(canvas, left + Theme.font().width(played) + Theme.PADDING, totalX - Theme.PADDING, rowY, progress.currentFraction());

        rowY += LINE_HEIGHT + Theme.GAP;
        renderKeys(canvas, player, left, right, rowY);

        rowY += LINE_HEIGHT + Theme.GAP;
        int barLeft = left + Theme.key(canvas, Keybind.VOLUME_DOWN.keyName(), left, rowY) + Theme.PADDING;
        String louder = Keybind.VOLUME_UP.keyName();
        int louderX = right - Theme.keyWidth(louder);
        Theme.key(canvas, louder, louderX, rowY);
        String volume = Math.round(player.settings().effectiveVolume() * 100) + "%";
        int volumeX = louderX - Theme.PADDING - Theme.font().width(volume);
        Theme.text(canvas, volume, volumeX, Theme.centerText(rowY, LINE_HEIGHT), WIDTH, Theme.textMuted());
        renderBar(canvas, barLeft, volumeX - Theme.PADDING, rowY, player.settings().effectiveVolume());
    }

    private static void renderBar(Canvas canvas, int left, int right, int y, double fraction) {
        Theme.progressBar(canvas, left, y + (LINE_HEIGHT - BAR_HEIGHT) / 2, right - left, BAR_HEIGHT, fraction);
    }

    /** Spreads the buttons of the player over the row, each with its key before it. */
    private static void renderKeys(Canvas canvas, MusicPlayer player, int left, int right, int y) {
        Keybind[] keys = {Keybind.PREVIOUS_TRACK, Keybind.PLAY_PAUSE, Keybind.NEXT_TRACK, Keybind.MUTE};
        Icon[] icons = {Icon.PREVIOUS, player.state() == State.PLAYING ? Icon.PAUSE : Icon.PLAY, Icon.NEXT,
                player.settings().muted() ? Icon.VOLUME_OFF : Icon.VOLUME};
        String[] names = new String[keys.length];
        int space = right - left - keys.length * (Theme.GAP + Icon.SIZE);
        for (int i = 0; i < keys.length; i++) {
            // The user may have chosen keys with long names.
            names[i] = Theme.fit(keys[i].keyName(), MAX_KEY_WIDTH);
            space -= Theme.keyWidth(names[i]);
        }
        int x = left;
        for (int i = 0; i < keys.length; i++) {
            int iconX = x + Theme.key(canvas, names[i], x, y) + Theme.GAP;
            Theme.icon(canvas, icons[i], iconX, y, Theme.text());
            x = iconX + Icon.SIZE + Math.max(1, space / (keys.length - 1));
        }
    }
}
