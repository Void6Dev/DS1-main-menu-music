package com.void2.simplemusicplayer.client.gui;

import com.void2.simplemusicplayer.Java17;
import com.void2.simplemusicplayer.SimpleMusicPlayer;
import com.void2.simplemusicplayer.config.MusicConfig;
import com.void2.simplemusicplayer.library.Track;
import com.void2.simplemusicplayer.platform.Canvas;
import com.void2.simplemusicplayer.platform.Platform;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.List;

/**
 * The look of the whole mod. Screens, widgets and toasts take every color, size and drawing primitive from here, so
 * restyling the interface mostly means editing this class.
 */
public final class Theme {
    /** Things that destroy or have failed. */
    public static final int DANGER = 0xFFFF5555;
    public static final int SUCCESS = 0xFF88FF88;
    public static final int FAVORITE = 0xFFFFAA00;
    /** Default colors of the lists that are not made by the user. */
    public static final int FAVORITES_LIST = 0xFFFF5388;
    public static final int GAME_MUSIC_LIST = 0xFF5DBA45;

    public static final int GAP = 3;
    public static final int PADDING = 6;
    public static final int CONTROL_HEIGHT = 16;
    public static final int HEADER_HEIGHT = 20;
    /** Height of capital letters; what looks centered is centered by this, not by the line height. */
    public static final int TEXT_HEIGHT = 8;

    public static final int CHECK_BOX = 10;
    /** Height of the check mark in each of its columns. */
    private static final int[] CHECK_MARK = {4, 5, 6, 5, 4, 3};

    /** How strongly the color of a cover shines on the panel beside it. */
    private static final float GLOW = 0.4f;
    private static final int SHADOW = 0x38000000;
    private static final int MIN_ARTIST_WIDTH = 24;
    private static final long TEXT_PAUSE_MILLIS = 1500;
    private static final long TEXT_MILLIS_PER_PIXEL = 40;

    private static List<String> paletteSource = List.of();
    private static Palette palette;

    private Theme() {}

    // ---- colors ----

    /** Follows the settings, so a new color is visible at once everywhere. */
    private static Palette palette() {
        List<String> source = List.of(MusicConfig.ACCENT_COLOR.get(), MusicConfig.PANEL_COLOR.get(), MusicConfig.TEXT_COLOR.get());
        if (!source.equals(paletteSource)) {
            palette = Palette.of(MusicConfig.parseColor(source.get(0)), MusicConfig.parseColor(source.get(1)),
                    MusicConfig.parseColor(source.get(2)));
            paletteSource = source;
        }
        return palette;
    }

    public static int scrim() {
        return palette().scrim();
    }

    public static int inset() {
        return palette().inset();
    }

    public static int control() {
        return palette().control();
    }

    public static int controlHover() {
        return palette().controlHover();
    }

    public static int controlBorder() {
        return palette().controlBorder();
    }

    public static int groove() {
        return palette().groove();
    }

    public static int accent() {
        return palette().accent();
    }

    public static int accentHover() {
        return palette().accentHover();
    }

    public static int accentDim() {
        return palette().accentDim();
    }

    public static int selection() {
        return palette().selection();
    }

    public static int onAccent() {
        return palette().onAccent();
    }

    public static int text() {
        return palette().text();
    }

    public static int textMuted() {
        return palette().textMuted();
    }

    public static int textDisabled() {
        return palette().textDisabled();
    }

    /** Changes the opacity of a color, for fading. */
    private static int fade(int color, float opacity) {
        return Palette.withAlpha(color, Math.round((color >>> 24) * Java17.clamp(opacity, 0f, 1f)));
    }

    // ---- text ----

    public static MutableComponent translate(String key, Object... args) {
        return Component.translatable("gui." + SimpleMusicPlayer.MODID + "." + key, args);
    }

    public static Font font() {
        return Minecraft.getInstance().font;
    }

    // ---- shapes ----

    /** Background of a screen or a notification: rounded, with a thin border and a soft shadow. */
    public static void panel(Canvas canvas, int x, int y, int width, int height) {
        round(canvas, x - 2, y - 1, width + 4, height + 4, SHADOW);
        round(canvas, x - 1, y - 1, width + 2, height + 3, SHADOW);
        canvas.fill(x + 1, y + 1, x + width - 1, y + height - 1, palette().panel());
        frame(canvas, x, y, width, height);
    }

    /** The border of a panel; draw it again after filling parts of the panel up to its edge. */
    public static void frame(Canvas canvas, int x, int y, int width, int height) {
        int color = palette().panelBorder();
        int right = x + width;
        int bottom = y + height;
        canvas.fill(x + 2, y, right - 2, y + 1, color);
        canvas.fill(x + 2, bottom - 1, right - 2, bottom, color);
        canvas.fill(x, y + 2, x + 1, bottom - 2, color);
        canvas.fill(right - 1, y + 2, right, bottom - 2, color);
        canvas.fill(x + 1, y + 1, x + 2, y + 2, color);
        canvas.fill(right - 2, y + 1, right - 1, y + 2, color);
        canvas.fill(x + 1, bottom - 2, x + 2, bottom - 1, color);
        canvas.fill(right - 2, bottom - 2, right - 1, bottom - 1, color);
    }

    /** A rectangle without its corner pixels. */
    public static void round(Canvas canvas, int x, int y, int width, int height, int color) {
        canvas.fill(x + 1, y, x + width - 1, y + height, color);
        canvas.fill(x, y + 1, x + 1, y + height - 1, color);
        canvas.fill(x + width - 1, y + 1, x + width, y + height - 1, color);
    }

    /** A rounded rectangle with a border of one pixel. */
    public static void box(Canvas canvas, int x, int y, int width, int height, int fill, int border) {
        round(canvas, x, y, width, height, border);
        canvas.fill(x + 1, y + 1, x + width - 1, y + height - 1, fill);
    }

    /** A border of one pixel with sharp corners. */
    public static void outline(Canvas canvas, int x, int y, int width, int height, int color) {
        canvas.fill(x, y, x + width, y + 1, color);
        canvas.fill(x, y + height - 1, x + width, y + height, color);
        canvas.fill(x, y + 1, x + 1, y + height - 1, color);
        canvas.fill(x + width - 1, y + 1, x + width, y + height - 1, color);
    }

    /** The color of a cover that fades out to the right. */
    public static void glow(Canvas canvas, int x, int y, int width, int height, int color) {
        canvas.gradientToRight(x, y, x + width, y + height, fade(color, GLOW), fade(color, 0));
    }

    /** A bar that is filled from the left; with an unknown fraction a part of it runs back and forth. */
    public static void progressBar(Canvas canvas, int x, int y, int width, int height, double fraction) {
        canvas.fill(x, y, x + width, y + height, groove());
        if (fraction >= 0) {
            canvas.fill(x, y, x + (int) Math.round(width * Math.min(1, fraction)), y + height, accent());
        } else {
            int part = width / 3;
            double phase = Platform.millis() % 1600 / 800.0;
            int start = (int) ((phase < 1 ? phase : 2 - phase) * (width - part));
            canvas.fill(x + start, y, x + start + part, y + height, accent());
        }
    }

    /** Three bars that dance while music plays. They take the place of an icon. */
    public static void playingBars(Canvas canvas, int x, int y, boolean moving) {
        for (int bar = 0; bar < 3; bar++) {
            double wave = moving ? Math.sin(Platform.millis() / (130.0 + 35 * bar) + 2 * bar) : -0.6;
            int height = (int) Math.round(5 + 3 * wave);
            int left = x + 2 + 3 * bar;
            canvas.fill(left, y + 10 - height, left + 2, y + 10, accent());
        }
    }

    /** Six dots that tell that a row can be dragged. */
    public static void grip(Canvas canvas, int x, int y, int color) {
        for (int dot = 0; dot < 6; dot++) {
            int left = x + dot % 2 * 2;
            int top = y + dot / 2 * 2;
            canvas.fill(left, top, left + 1, top + 1, color);
        }
    }

    public static void checkBox(Canvas canvas, int x, int y, boolean checked) {
        round(canvas, x, y, CHECK_BOX, CHECK_BOX, checked ? accent() : groove());
        if (!checked) return;
        for (int column = 0; column < CHECK_MARK.length; column++) {
            int left = x + 2 + column;
            int top = y + CHECK_MARK[column];
            canvas.fill(left, top, left + 1, top + 2, onAccent());
        }
    }

    /** True if a control should look like it reacts to the user. A click alone does not leave it highlighted. */
    public static boolean isHot(AbstractWidget widget) {
        return widget.active && (widget.isHovered() || widget.isFocused() && Minecraft.getInstance().getLastInputType().isKeyboard());
    }

    /** Draws a key of the keyboard and returns its width. */
    public static int key(Canvas canvas, String name, int x, int y) {
        int width = keyWidth(name);
        round(canvas, x, y, width, TEXT_HEIGHT + 4, controlBorder());
        round(canvas, x, y, width, TEXT_HEIGHT + 3, control());
        canvas.text(name, x + 3, y + 2, text());
        return width;
    }

    public static int keyWidth(String name) {
        return font().width(name) + 5;
    }

    /** The mod's own screens have tooltips of this look; vanilla screens keep the vanilla one. */
    public static boolean stylesTooltips() {
        return Platform.screen() instanceof ThemedScreen;
    }

    public static void horizontalLine(Canvas canvas, int x, int y, int width) {
        canvas.fill(x, y, x + width, y + 1, controlBorder());
    }

    public static void icon(Canvas canvas, Icon icon, int x, int y, int color) {
        canvas.sprite(icon.sprite, x, y, Icon.SIZE, color);
    }

    /** Draws one line, shortened with an ellipsis if it is wider than {@code maxWidth}. */
    public static void text(Canvas canvas, String text, int x, int y, int maxWidth, int color) {
        canvas.text(fit(text, maxWidth), x, y, color);
    }

    /** Draws one line; one that does not fit moves slowly to its end and back. */
    public static void movingText(Canvas canvas, String text, int x, int y, int maxWidth, int color) {
        int hidden = font().width(text) - maxWidth;
        if (hidden <= 0) {
            canvas.text(text, x, y, color);
            return;
        }
        long way = hidden * TEXT_MILLIS_PER_PIXEL;
        long time = Platform.millis() % (2 * (way + TEXT_PAUSE_MILLIS));
        boolean back = time >= way + TEXT_PAUSE_MILLIS;
        long moved = Math.max(0, time % (way + TEXT_PAUSE_MILLIS) - TEXT_PAUSE_MILLIS);
        int offset = (int) (moved / TEXT_MILLIS_PER_PIXEL);
        canvas.enableScissor(x, y - 1, x + maxWidth, y + font().lineHeight);
        canvas.text(text, x - (back ? hidden - offset : offset), y, color);
        canvas.disableScissor();
    }

    /** Draws the song and, if there is space left, the artist after it. */
    public static void trackText(Canvas canvas, Track track, int x, int y, int maxWidth, int color) {
        trackText(canvas, track.song(), track.artist(), x, y, maxWidth, color, textMuted());
    }

    public static void trackText(Canvas canvas, String song, String artist, int x, int y, int maxWidth, int color, int artistColor) {
        String shownSong = fit(song, maxWidth);
        canvas.text(shownSong, x, y, color);
        int artistX = x + font().width(shownSong) + 2 * GAP;
        int space = x + maxWidth - artistX;
        if (!artist.isEmpty() && space >= MIN_ARTIST_WIDTH) text(canvas, artist, artistX, y, space, artistColor);
    }

    public static void centeredText(Canvas canvas, String text, int centerX, int y, int maxWidth, int color) {
        String fitting = fit(text, maxWidth);
        canvas.text(fitting, centerX - font().width(fitting) / 2, y, color);
    }

    public static void text(Canvas canvas, Component text, int x, int y, int maxWidth, int color) {
        text(canvas, text.getString(), x, y, maxWidth, color);
    }

    public static String fit(String text, int maxWidth) {
        Font font = font();
        if (font.width(text) <= maxWidth) return text;
        String ellipsis = "…";
        return font.plainSubstrByWidth(text, Math.max(0, maxWidth - font.width(ellipsis))).stripTrailing() + ellipsis;
    }

    public static int centerText(int y, int height) {
        return y + (height - TEXT_HEIGHT) / 2;
    }

    public static String formatTime(double seconds) {
        long total = Math.max(0, Math.round(seconds));
        long hours = total / 3600;
        return hours > 0
                ? "%d:%02d:%02d".formatted(hours, total / 60 % 60, total % 60)
                : "%d:%02d".formatted(total / 60, total % 60);
    }
}
