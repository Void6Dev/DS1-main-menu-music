package com.void2.simplemusicplayer.client.gui.overlay;

import com.void2.simplemusicplayer.client.Keybind;
import com.void2.simplemusicplayer.client.MusicClient;
import com.void2.simplemusicplayer.client.gui.ImportScreen;
import com.void2.simplemusicplayer.client.gui.PlayerScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** Everything the mod draws over the game outside of its own screens. */
public final class Overlays {
    /** Above items and tooltips of the screen below. */
    private static final float LAYER = 500;

    private final MusicClient client;
    private final TrackToast trackToast;
    private final DownloadToast downloadToast;

    public Overlays(MusicClient client) {
        this.client = client;
        trackToast = new TrackToast(client);
        downloadToast = new DownloadToast(client);
    }

    public void listen(IEventBus gameBus) {
        client.player().onTrackStarted(trackToast::show);
        client.player().onBackgroundStarted(track -> {
            if (Minecraft.getInstance().level != null) trackToast.show(track);
        });
        gameBus.addListener(RenderGuiEvent.Post.class, event -> {
            // The hud is also drawn below open screens.
            if (client.isEnabled() && Minecraft.getInstance().screen == null) renderInWorld(event.getGuiGraphics());
        });
        gameBus.addListener(ScreenEvent.Render.Post.class, event -> {
            if (!showsDownloads()) return;
            onTop(event.getGuiGraphics(), () -> downloadToast.render(event.getGuiGraphics(), event.getMouseX(), event.getMouseY()));
        });
        gameBus.addListener(ScreenEvent.MouseButtonPressed.Pre.class, event -> {
            if (showsDownloads() && downloadToast.click(event.getMouseX(), event.getMouseY())) event.setCanceled(true);
        });
    }

    private void renderInWorld(GuiGraphics graphics) {
        onTop(graphics, () -> {
            if (Keybind.isHudOpen()) QuickHud.render(graphics, client);
            else trackToast.render(graphics);
            downloadToast.render(graphics, -1, -1);
        });
    }

    /** The player shows downloads itself. */
    private boolean showsDownloads() {
        Screen screen = Minecraft.getInstance().screen;
        return client.isEnabled() && !(screen instanceof PlayerScreen || screen instanceof ImportScreen);
    }

    private static void onTop(GuiGraphics graphics, Runnable drawing) {
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, LAYER);
        drawing.run();
        graphics.pose().popPose();
    }
}
