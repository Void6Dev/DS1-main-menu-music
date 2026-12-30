package com.void2.simplemusicplayer.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import com.void2.simplemusicplayer.SimpleMusicPlayer;
import com.void2.simplemusicplayer.config.MusicConfig;
import com.void2.simplemusicplayer.library.Track;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FastColor;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;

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
        return Palette.withAlpha(color, Math.round((color >>> 24) * Math.clamp(opacity, 0f, 1f)));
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
    public static void panel(GuiGraphics graphics, int x, int y, int width, int height) {
        round(graphics, x - 2, y - 1, width + 4, height + 4, SHADOW);
        round(graphics, x - 1, y - 1, width + 2, height + 3, SHADOW);
        graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, palette().panel());
        frame(graphics, x, y, width, height);
    }

    /** The border of a panel; draw it again after filling parts of the panel up to its edge. */
    public static void frame(GuiGraphics graphics, int x, int y, int width, int height) {
        int color = palette().panelBorder();
        int right = x + width;
        int bottom = y + height;
        graphics.fill(x + 2, y, right - 2, y + 1, color);
        graphics.fill(x + 2, bottom - 1, right - 2, bottom, color);
        graphics.fill(x, y + 2, x + 1, bottom - 2, color);
        graphics.fill(right - 1, y + 2, right, bottom - 2, color);
        graphics.fill(x + 1, y + 1, x + 2, y + 2, color);
        graphics.fill(right - 2, y + 1, right - 1, y + 2, color);
        graphics.fill(x + 1, bottom - 2, x + 2, bottom - 1, color);
        graphics.fill(right - 2, bottom - 2, right - 1, bottom - 1, color);
    }

    /** A rectangle without its corner pixels. */
    public static void round(GuiGraphics graphics, int x, int y, int width, int height, int color) {
        graphics.fill(x + 1, y, x + width - 1, y + height, color);
        graphics.fill(x, y + 1, x + 1, y + height - 1, color);
        graphics.fill(x + width - 1, y + 1, x + width, y + height - 1, color);
    }

    /** A rounded rectangle with a border of one pixel. */
    public static void box(GuiGraphics graphics, int x, int y, int width, int height, int fill, int border) {
        round(graphics, x, y, width, height, border);
        graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, fill);
    }

    /** The color of a cover that fades out to the right. */
    public static void glow(GuiGraphics graphics, int x, int y, int width, int height, int color) {
        // The game only draws gradients from top to bottom, so this one is turned.
        graphics.pose().pushPose();
        graphics.pose().translate(x, y + height, 0);
        graphics.pose().mulPose(Axis.ZP.rotationDegrees(-90));
        graphics.fillGradient(0, 0, height, width, fade(color, GLOW), fade(color, 0));
        graphics.pose().popPose();
    }

    /** A bar that is filled from the left; with an unknown fraction a part of it runs back and forth. */
    public static void progressBar(GuiGraphics graphics, int x, int y, int width, int height, double fraction) {
        graphics.fill(x, y, x + width, y + height, groove());
        if (fraction >= 0) {
            graphics.fill(x, y, x + (int) Math.round(width * Math.min(1, fraction)), y + height, accent());
        } else {
            int part = width / 3;
            double phase = Util.getMillis() % 1600 / 800.0;
            int start = (int) ((phase < 1 ? phase : 2 - phase) * (width - part));
            graphics.fill(x + start, y, x + start + part, y + height, accent());
        }
    }

    /** Three bars that dance while music plays. They take the place of an icon. */
    public static void playingBars(GuiGraphics graphics, int x, int y, boolean moving) {
        for (int bar = 0; bar < 3; bar++) {
            double wave = moving ? Math.sin(Util.getMillis() / (130.0 + 35 * bar) + 2 * bar) : -0.6;
            int height = (int) Math.round(5 + 3 * wave);
            int left = x + 2 + 3 * bar;
            graphics.fill(left, y + 10 - height, left + 2, y + 10, accent());
        }
    }

    /** Six dots that tell that a row can be dragged. */
    public static void grip(GuiGraphics graphics, int x, int y, int color) {
        for (int dot = 0; dot < 6; dot++) {
            int left = x + dot % 2 * 2;
            int top = y + dot / 2 * 2;
            graphics.fill(left, top, left + 1, top + 1, color);
        }
    }

    public static void checkBox(GuiGraphics graphics, int x, int y, boolean checked) {
        round(graphics, x, y, CHECK_BOX, CHECK_BOX, checked ? accent() : groove());
        if (!checked) return;
        for (int column = 0; column < CHECK_MARK.length; column++) {
            int left = x + 2 + column;
            int top = y + CHECK_MARK[column];
            graphics.fill(left, top, left + 1, top + 2, onAccent());
        }
    }

    /** True if a control should look like it reacts to the user. A click alone does not leave it highlighted. */
    public static boolean isHot(AbstractWidget widget) {
        return widget.active && (widget.isHovered() || widget.isFocused() && Minecraft.getInstance().getLastInputType().isKeyboard());
    }

    /** Draws a key of the keyboard and returns its width. */
    public static int key(GuiGraphics graphics, String name, int x, int y) {
        int width = keyWidth(name);
        round(graphics, x, y, width, TEXT_HEIGHT + 4, controlBorder());
        round(graphics, x, y, width, TEXT_HEIGHT + 3, control());
        graphics.drawString(font(), name, x + 3, y + 2, text(), false);
        return width;
    }

    public static int keyWidth(String name) {
        return font().width(name) + 5;
    }

    /** Restyles the tooltips of the mod's own screens; vanilla screens keep the vanilla look. */
    public static void styleTooltip(RenderTooltipEvent.Color event) {
        if (!(Minecraft.getInstance().screen instanceof ThemedScreen)) return;
        event.setBackground(control());
        event.setBorderStart(controlBorder());
        event.setBorderEnd(controlBorder());
    }

    public static void horizontalLine(GuiGraphics graphics, int x, int y, int width) {
        graphics.fill(x, y, x + width, y + 1, controlBorder());
    }

    public static void icon(GuiGraphics graphics, Icon icon, int x, int y, int color) {
        RenderSystem.enableBlend();
        graphics.setColor(FastColor.ARGB32.red(color) / 255f, FastColor.ARGB32.green(color) / 255f,
                FastColor.ARGB32.blue(color) / 255f, FastColor.ARGB32.alpha(color) / 255f);
        graphics.blitSprite(icon.sprite, x, y, Icon.SIZE, Icon.SIZE);
        graphics.setColor(1f, 1f, 1f, 1f);
    }

    /** Draws one line, shortened with an ellipsis if it is wider than {@code maxWidth}. */
    public static void text(GuiGraphics graphics, String text, int x, int y, int maxWidth, int color) {
        graphics.drawString(font(), fit(text, maxWidth), x, y, color, false);
    }

    /** Draws one line; one that does not fit moves slowly to its end and back. */
    public static void movingText(GuiGraphics graphics, String text, int x, int y, int maxWidth, int color) {
        int hidden = font().width(text) - maxWidth;
        if (hidden <= 0) {
            graphics.drawString(font(), text, x, y, color, false);
            return;
        }
        long way = hidden * TEXT_MILLIS_PER_PIXEL;
        long time = Util.getMillis() % (2 * (way + TEXT_PAUSE_MILLIS));
        boolean back = time >= way + TEXT_PAUSE_MILLIS;
        long moved = Math.max(0, time % (way + TEXT_PAUSE_MILLIS) - TEXT_PAUSE_MILLIS);
        int offset = (int) (moved / TEXT_MILLIS_PER_PIXEL);
        graphics.enableScissor(x, y - 1, x + maxWidth, y + font().lineHeight);
        graphics.drawString(font(), text, x - (back ? hidden - offset : offset), y, color, false);
        graphics.disableScissor();
    }

    /** Draws the song and, if there is space left, the artist after it. */
    public static void trackText(GuiGraphics graphics, Track track, int x, int y, int maxWidth, int color) {
        trackText(graphics, track.song(), track.artist(), x, y, maxWidth, color, textMuted());
    }

    public static void trackText(GuiGraphics graphics, String song, String artist, int x, int y, int maxWidth, int color, int artistColor) {
        String shownSong = fit(song, maxWidth);
        graphics.drawString(font(), shownSong, x, y, color, false);
        int artistX = x + font().width(shownSong) + 2 * GAP;
        int space = x + maxWidth - artistX;
        if (!artist.isEmpty() && space >= MIN_ARTIST_WIDTH) text(graphics, artist, artistX, y, space, artistColor);
    }

    public static void centeredText(GuiGraphics graphics, String text, int centerX, int y, int maxWidth, int color) {
        String fitting = fit(text, maxWidth);
        graphics.drawString(font(), fitting, centerX - font().width(fitting) / 2, y, color, false);
    }

    public static void text(GuiGraphics graphics, Component text, int x, int y, int maxWidth, int color) {
        text(graphics, text.getString(), x, y, maxWidth, color);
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
