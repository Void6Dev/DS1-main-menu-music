package com.void2.simplemusicplayer.client.gui.widget;

import com.void2.simplemusicplayer.audio.PlaybackSnapshot.State;
import com.void2.simplemusicplayer.client.MusicClient;
import com.void2.simplemusicplayer.client.gui.Icon;
import com.void2.simplemusicplayer.client.gui.Theme;
import com.void2.simplemusicplayer.library.Track;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * Tracks with covers: a click plays one, the star makes it a favorite, the dots or the right button open its menu. The
 * dots and the empty star are only shown in the row under the mouse. In a playlist the rows can be dragged to another
 * place: the row follows the mouse and the others make room for it.
 */
public final class TrackList extends ScrollList<Track> {
    /** What happens to a track; implemented by the screen. */
    public interface Actions {
        void play(Track track);

        void openMenu(Track track, int x, int y);

        /** True if the user may change the order of the rows. */
        boolean canMove();

        /** @param before the track that will follow the moved one, null for the end of the list */
        void move(Track track, Track before);
    }

    private static final int ROW_HEIGHT = 16;
    private static final int COVER_SIZE = 12;
    private static final int BUTTON_WIDTH = Icon.SIZE + 2;
    private static final int DRAG_THRESHOLD = 3;
    /** Space for the dots that show that a row can be dragged. */
    private static final int GRIP_WIDTH = 5;
    /** The list scrolls while a row is held this close to its edge. */
    private static final int SCROLL_ZONE = 8;
    private static final double SCROLL_PIXELS_PER_MILLI = 0.12;

    private final MusicClient client;
    private final Actions actions;
    private Track pressed;
    private double pressedY;
    /** Distance from the upper edge of the pressed row to the mouse. */
    private double grabOffset;
    private double mouseY;
    private boolean moving;
    /** Where the moved track was and where it would be now. */
    private int fromIndex;
    private int toIndex;
    private long lastUpdate;

    public TrackList(int x, int y, int width, int height, MusicClient client, Actions actions) {
        super(x, y, width, height, ROW_HEIGHT, Theme.translate("tracks"));
        this.client = client;
        this.actions = actions;
    }

    private int menuX() {
        return rowRight() - BUTTON_WIDTH;
    }

    private int starX() {
        return menuX() - BUTTON_WIDTH;
    }

    // ---- input ----

    @Override
    protected void clickRow(Track track, double mouseX, double mouseY, int button) {
        if (button == RIGHT_BUTTON || mouseX >= menuX()) {
            actions.openMenu(track, (int) mouseX, (int) mouseY);
        } else if (mouseX >= starX()) {
            client.playlists().toggleFavorite(track.key());
        } else if (actions.canMove()) {
            // Whether it is a click or a move is known only when the button is released.
            pressed = track;
            pressedY = mouseY;
            fromIndex = rows().indexOf(track);
            grabOffset = mouseY - rowY(fromIndex);
        } else {
            actions.play(track);
        }
    }

    @Override
    protected void onDrag(double mouseX, double mouseY, double dragX, double dragY) {
        super.onDrag(mouseX, mouseY, dragX, dragY);
        this.mouseY = mouseY;
        if (pressed != null && Math.abs(mouseY - pressedY) >= DRAG_THRESHOLD) moving = true;
        if (moving) updateTarget();
    }

    private void updateTarget() {
        toIndex = (int) Math.clamp(Math.round((mouseY - grabOffset - rowY(0)) / rowHeight), 0, rows().size() - 1);
    }

    /** Scrolls while a row is held at the edge, even if the mouse does not move. */
    @Override
    protected void update() {
        long now = Util.getMillis();
        long elapsed = now - lastUpdate;
        lastUpdate = now;
        if (!moving) return;
        if (!rows().contains(pressed)) {
            cancelMove();
            return;
        }
        if (mouseY < getY() + SCROLL_ZONE) scrollTo(scroll() - elapsed * SCROLL_PIXELS_PER_MILLI);
        else if (mouseY > getBottom() - SCROLL_ZONE) scrollTo(scroll() + elapsed * SCROLL_PIXELS_PER_MILLI);
        updateTarget();
    }

    /** Puts the dragged row back. Returns false if no row is being dragged. */
    public boolean cancelMove() {
        boolean cancelled = moving;
        pressed = null;
        moving = false;
        return cancelled;
    }

    @Override
    public void onRelease(double mouseX, double mouseY) {
        super.onRelease(mouseX, mouseY);
        Track track = pressed;
        if (track == null) return;
        if (!cancelMove()) {
            actions.play(track);
        } else if (toIndex != fromIndex) {
            int next = toIndex > fromIndex ? toIndex + 1 : toIndex;
            actions.move(track, next < rows().size() ? rows().get(next) : null);
        }
    }

    // ---- drawing ----

    @Override
    protected void renderRow(GuiGraphics graphics, Track track, int index, int y, boolean hovered, int mouseX, int mouseY) {
        if (!moving) {
            renderTrack(graphics, track, y, hovered, mouseX);
        } else if (track != pressed) {
            boolean movesUp = index > fromIndex && index <= toIndex;
            boolean movesDown = index < fromIndex && index >= toIndex;
            renderTrack(graphics, track, movesUp ? y - rowHeight : movesDown ? y + rowHeight : y, false, mouseX);
        }
    }

    private void renderTrack(GuiGraphics graphics, Track track, int y, boolean hovered, int mouseX) {
        boolean current = client.player().current().filter(track::is).isPresent();
        renderRowBackground(graphics, y, current, hovered);

        int coverX = rowLeft() + 2;
        int coverY = y + (rowHeight - COVER_SIZE) / 2;
        if (actions.canMove()) {
            Theme.grip(graphics, coverX, y + (rowHeight - 5) / 2, hovered ? Theme.text() : Theme.textDisabled());
            coverX += GRIP_WIDTH;
        }
        if (current) Theme.playingBars(graphics, coverX, coverY, client.player().state() == State.PLAYING);
        else if (!client.covers().draw(graphics, track.cover(), coverX, coverY, COVER_SIZE)) {
            Theme.icon(graphics, Icon.MUSIC, coverX, coverY, Theme.textDisabled());
        }

        String duration = client.durations().get(track).map(Theme::formatTime).orElse("");
        int durationX = rowRight() - Theme.GAP - Theme.font().width(duration);
        boolean favorite = client.playlists().isFavorite(track.key());
        // The buttons take the place of the duration while the mouse is over the row.
        int favoriteX = hovered ? starX() + 1 : durationX - Theme.GAP - Icon.SIZE;
        int textEnd = hovered || favorite ? favoriteX : durationX;
        int textX = coverX + COVER_SIZE + Theme.GAP + 1;
        int textY = Theme.centerText(y, rowHeight);
        Theme.trackText(graphics, track, textX, textY, textEnd - Theme.GAP - textX, current ? Theme.accent() : Theme.text());

        int iconY = y + (rowHeight - Icon.SIZE) / 2;
        if (hovered) {
            boolean onMenu = mouseX >= menuX();
            boolean onStar = mouseX >= starX() && !onMenu;
            Theme.icon(graphics, Icon.DOTS, menuX() + 1, iconY, onMenu ? Theme.text() : Theme.textMuted());
            if (!favorite) Theme.icon(graphics, Icon.STAR, favoriteX, iconY, onStar ? Theme.text() : Theme.textMuted());
        } else {
            Theme.text(graphics, duration, durationX, textY, rowRight() - durationX, Theme.textMuted());
        }
        if (favorite) Theme.icon(graphics, Icon.STAR_ON, favoriteX, iconY, Theme.FAVORITE);
    }

    @Override
    protected void renderOverlay(GuiGraphics graphics) {
        if (!moving) return;
        int y = Math.clamp((int) Math.round(mouseY - grabOffset), getY(), Math.max(getY(), getBottom() - rowHeight));
        // Covers sit on the same layer as text, so the held row has to be above both.
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 10);
        Theme.box(graphics, rowLeft(), y, rowRight() - rowLeft(), rowHeight, Theme.controlHover(), Theme.accent());
        renderTrack(graphics, pressed, y, false, -1);
        graphics.pose().popPose();
    }

    @Override
    protected Component describe(Track track) {
        return Component.literal(track.title());
    }
}
