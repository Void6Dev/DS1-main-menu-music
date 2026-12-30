package com.void2.simplemusicplayer.client.gui.overlay;

import com.mojang.blaze3d.systems.RenderSystem;
import com.void2.simplemusicplayer.client.MusicClient;
import com.void2.simplemusicplayer.client.gui.Theme;
import com.void2.simplemusicplayer.client.gui.widget.NowPlaying;
import com.void2.simplemusicplayer.config.MusicConfig;
import com.void2.simplemusicplayer.library.Track;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;

/** Tells which track has started and which one follows. Waits while a screen is open. */
final class TrackToast {
    private static final int WIDTH = 160;
    private static final int PADDING = 4;
    private static final int COVER_SIZE = 22;
    private static final int HEIGHT = COVER_SIZE + 2 * PADDING;
    private static final long SHOWN_MILLIS = 3500;
    private static final long FADE_MILLIS = 500;
    /** A longer pause between frames means that the toast was not drawn, for example behind a screen. */
    private static final long MAX_FRAME_MILLIS = 100;

    private final MusicClient client;
    private Track track;
    private long shownMillis;
    private long lastFrame;

    TrackToast(MusicClient client) {
        this.client = client;
    }

    void show(Track started) {
        track = started;
        shownMillis = 0;
    }

    void render(GuiGraphics graphics) {
        if (track == null) return;
        long now = Util.getMillis();
        shownMillis += Math.min(now - lastFrame, MAX_FRAME_MILLIS);
        lastFrame = now;
        if (shownMillis >= SHOWN_MILLIS || !MusicConfig.SHOW_TRACK_TOAST.get()) {
            track = null;
            return;
        }

        float opacity = Math.min(1f, Math.min(shownMillis, SHOWN_MILLIS - shownMillis) / (float) FADE_MILLIS);
        int x = MusicConfig.TOAST_POSITION.get().x(graphics.guiWidth(), WIDTH, Theme.GAP);
        int y = MusicConfig.TOAST_POSITION.get().y(graphics.guiHeight(), HEIGHT, Theme.GAP);
        // Slides out of the nearest edge instead of changing the opacity: text cannot be drawn half transparent reliably.
        int hidden = Math.round((1 - opacity) * (WIDTH + Theme.GAP));
        x += x < graphics.guiWidth() / 2 ? -hidden : hidden;

        RenderSystem.enableBlend();
        Theme.panel(graphics, x, y, WIDTH, HEIGHT);
        NowPlaying.drawGlow(graphics, client, track, x + 1, y + 2, WIDTH - 2, HEIGHT - 4);
        NowPlaying.drawCover(graphics, client, track, x + PADDING, y + PADDING, COVER_SIZE);
        int textX = x + 2 * PADDING + COVER_SIZE + 1;
        int textWidth = x + WIDTH - PADDING - textX;
        Theme.trackText(graphics, track, textX, y + PADDING + 2, textWidth, Theme.text());
        String secondLine = client.player().upcoming().map(next -> Theme.translate("toast.next", next.title()).getString()).orElse(track.artist());
        Theme.text(graphics, secondLine, textX, y + PADDING + 13, textWidth, Theme.textMuted());
    }
}
