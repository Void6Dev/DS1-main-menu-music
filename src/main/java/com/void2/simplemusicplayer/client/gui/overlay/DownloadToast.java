package com.void2.simplemusicplayer.client.gui.overlay;

import com.void2.simplemusicplayer.client.MusicClient;
import com.void2.simplemusicplayer.client.gui.Icon;
import com.void2.simplemusicplayer.client.gui.StatusText;
import com.void2.simplemusicplayer.client.gui.Theme;
import com.void2.simplemusicplayer.client.gui.ThemedScreen;
import com.void2.simplemusicplayer.config.MusicConfig;
import com.void2.simplemusicplayer.config.ToastPosition;
import com.void2.simplemusicplayer.download.DownloadStatus;
import com.void2.simplemusicplayer.download.DownloadStatus.Phase;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** Progress of a download or a conversion in the bottom corner; the cross cancels it or hides a failure. */
final class DownloadToast {
    private static final int WIDTH = 170;
    private static final int PADDING = 5;
    private static final int HEIGHT = 33;
    private static final int BAR_HEIGHT = 2;

    private final MusicClient client;

    DownloadToast(MusicClient client) {
        this.client = client;
    }

    private static boolean isInteresting(DownloadStatus status) {
        // The mod's own screens lead to the choice of tracks themselves.
        boolean choosing = status.phase() == Phase.CHOOSING && !(Minecraft.getInstance().screen instanceof ThemedScreen);
        return status.phase().isRunning() || status.phase() == Phase.FAILED || choosing;
    }

    private DownloadStatus status() {
        DownloadStatus download = client.downloads().status();
        return isInteresting(download) ? download : client.converter().status();
    }

    private static int x(int screenWidth) {
        // The other corner belongs to the notifications about tracks.
        ToastPosition corner = MusicConfig.TOAST_POSITION.get() == ToastPosition.BOTTOM_LEFT ? ToastPosition.BOTTOM_RIGHT : ToastPosition.BOTTOM_LEFT;
        return corner.x(screenWidth, WIDTH, Theme.GAP);
    }

    void render(GuiGraphics graphics, int mouseX, int mouseY) {
        DownloadStatus status = status();
        if (!isInteresting(status)) return;
        int x = x(graphics.guiWidth());
        int y = graphics.guiHeight() - HEIGHT - Theme.GAP;
        int textWidth = WIDTH - 2 * PADDING - Icon.SIZE - Theme.GAP;
        Theme.panel(graphics, x, y, WIDTH, HEIGHT);
        Theme.text(graphics, StatusText.of(status), x + PADDING, y + PADDING, textWidth, StatusText.color(status));
        Theme.text(graphics, StatusText.subject(status), x + PADDING, y + PADDING + 11, textWidth, Theme.textMuted());
        if (status.phase().isRunning()) {
            Theme.progressBar(graphics, x + PADDING, y + HEIGHT - PADDING - BAR_HEIGHT, WIDTH - 2 * PADDING, BAR_HEIGHT, status.totalFraction());
        }
        Theme.icon(graphics, Icon.CLOSE, crossX(x), y + PADDING, isOverCross(mouseX, mouseY) ? Theme.text() : Theme.textMuted());
    }

    private static int crossX(int x) {
        return x + WIDTH - PADDING - Icon.SIZE;
    }

    private static boolean isOverCross(double mouseX, double mouseY) {
        var window = Minecraft.getInstance().getWindow();
        int x = crossX(x(window.getGuiScaledWidth()));
        int y = window.getGuiScaledHeight() - HEIGHT - Theme.GAP + PADDING;
        return mouseX >= x - 2 && mouseX < x + Icon.SIZE + 2 && mouseY >= y - 2 && mouseY < y + Icon.SIZE + 2;
    }

    boolean click(double mouseX, double mouseY) {
        if (!isInteresting(status()) || !isOverCross(mouseX, mouseY)) return false;
        if (isInteresting(client.downloads().status())) {
            client.downloads().cancel();
            client.downloads().dismiss();
        } else {
            client.converter().cancel();
            client.converter().dismiss();
        }
        return true;
    }
}
