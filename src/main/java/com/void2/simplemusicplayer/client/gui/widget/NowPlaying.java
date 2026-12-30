package com.void2.simplemusicplayer.client.gui.widget;

import com.void2.simplemusicplayer.client.MusicClient;
import com.void2.simplemusicplayer.client.gui.Icon;
import com.void2.simplemusicplayer.client.gui.Theme;
import com.void2.simplemusicplayer.library.Track;
import com.void2.simplemusicplayer.player.MusicPlayer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/** Cover, song and artist of the current track; the tooltip shows the full title and the place in the queue. */
public final class NowPlaying extends AbstractWidget {
    private static final int LINE_HEIGHT = 11;

    private final MusicClient client;
    private Component details = Component.empty();

    /** The cover is a square as high as the widget. */
    public NowPlaying(int x, int y, int width, int height, MusicClient client) {
        super(x, y, width, height, Theme.translate("now_playing"));
        this.client = client;
        active = false; // Only shows, never takes clicks.
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        render(graphics, client, getX(), getY(), width, height);
        updateTooltip();
    }

    /** Draws the cover and two lines beside it; the notifications show the current track in the same way. */
    public static void render(GuiGraphics graphics, MusicClient client, int x, int y, int width, int height) {
        Track track = client.player().current().orElse(null);
        drawCover(graphics, client, track, x, y, height);
        int textX = x + height + Theme.GAP + 2;
        int textY = y + (height - LINE_HEIGHT - Theme.TEXT_HEIGHT) / 2;
        int textWidth = x + width - textX;
        if (track == null) {
            Theme.text(graphics, Theme.translate("nothing_playing"), textX, Theme.centerText(y, height), textWidth, Theme.textMuted());
            return;
        }
        Theme.movingText(graphics, track.song(), textX, textY, textWidth, Theme.text());
        String secondLine = track.artist().isEmpty() ? status(client).getString() : track.artist();
        Theme.text(graphics, secondLine, textX, textY + LINE_HEIGHT, textWidth, Theme.textMuted());
    }

    private void updateTooltip() {
        Component wanted = client.player().current()
                .map(track -> (Component) Component.literal(track.title() + "\n").append(status(client)))
                .orElse(Component.empty());
        if (wanted.equals(details)) return;
        details = wanted;
        setTooltip(client.player().current().isEmpty() ? null : Tooltip.create(details));
    }

    /** "Playing · 3 / 12", or where the background music belongs. */
    private static Component status(MusicClient client) {
        MusicPlayer player = client.player();
        if (client.situation().isPresent()) {
            return Theme.translate("situation.playing", Theme.translate("situation." + client.situation().get().name().toLowerCase(Locale.ROOT)));
        }
        Component state = switch (player.state()) {
            case PLAYING, LOADING -> Theme.translate("now_playing");
            case PAUSED -> Theme.translate("paused");
            case IDLE -> Theme.translate("nothing_playing");
        };
        int index = player.lineupIndex();
        return index < 0 ? state : Component.empty().append(state).append(" · " + (index + 1) + " / " + player.lineup().size());
    }

    /** @param track may be null */
    public static void drawCover(GuiGraphics graphics, MusicClient client, Track track, int x, int y, int size) {
        if (track != null && client.covers().draw(graphics, track.cover(), x, y, size)) return;
        Theme.round(graphics, x, y, size, size, Theme.control());
        Theme.icon(graphics, Icon.MUSIC, x + (size - Icon.SIZE) / 2, y + (size - Icon.SIZE) / 2, Theme.textDisabled());
    }

    /**
     * Lights the area around a track with the main color of its cover.
     *
     * @param track may be null
     */
    public static void drawGlow(GuiGraphics graphics, MusicClient client, Track track, int x, int y, int width, int height) {
        if (track != null) Theme.glow(graphics, x, y, width, height, client.covers().colorOf(track.cover(), Theme.accentDim()));
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        client.player().current().ifPresent(track -> output.add(NarratedElementType.TITLE, track.title()));
    }
}
