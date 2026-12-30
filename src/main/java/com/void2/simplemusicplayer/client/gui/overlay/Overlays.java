package com.void2.simplemusicplayer.client.gui.overlay;

import com.void2.simplemusicplayer.client.Keybind;
import com.void2.simplemusicplayer.client.MusicClient;
import com.void2.simplemusicplayer.client.gui.ImportScreen;
import com.void2.simplemusicplayer.client.gui.PlayerScreen;
import com.void2.simplemusicplayer.platform.Canvas;
import com.void2.simplemusicplayer.platform.GameEvents;
import com.void2.simplemusicplayer.platform.Platform;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** Everything the mod draws over the game outside of its own screens. */
public final class Overlays {
    private final MusicClient client;
    private final TrackToast trackToast;
    private final DownloadToast downloadToast;

    public Overlays(MusicClient client) {
        this.client = client;
        trackToast = new TrackToast(client);
        downloadToast = new DownloadToast(client);
    }

    public void listen() {
        client.player().onTrackStarted(trackToast::show);
        client.player().onBackgroundStarted(track -> {
            if (Minecraft.getInstance().level != null) trackToast.show(track);
        });
        GameEvents.onHudDrawn(canvas -> {
            // The hud is also drawn below open screens.
            if (client.isEnabled() && Platform.screen() == null) canvas.onTop(() -> renderInWorld(canvas));
        });
        GameEvents.onScreenDrawn((canvas, mouseX, mouseY) -> {
            if (showsDownloads()) canvas.onTop(() -> downloadToast.render(canvas, mouseX, mouseY));
        });
        GameEvents.onScreenClick((mouseX, mouseY) -> showsDownloads() && downloadToast.click(mouseX, mouseY));
    }

    private void renderInWorld(Canvas canvas) {
        if (Keybind.isHudOpen()) QuickHud.render(canvas, client);
        else trackToast.render(canvas);
        downloadToast.render(canvas, -1, -1);
    }

    /** The player shows downloads itself. */
    private boolean showsDownloads() {
        Screen screen = Platform.screen();
        return client.isEnabled() && !(screen instanceof PlayerScreen || screen instanceof ImportScreen);
    }
}
