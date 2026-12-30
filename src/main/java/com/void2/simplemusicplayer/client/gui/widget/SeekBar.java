package com.void2.simplemusicplayer.client.gui.widget;

import com.void2.simplemusicplayer.client.MusicClient;
import com.void2.simplemusicplayer.client.gui.Theme;
import net.minecraft.client.gui.GuiGraphics;

/** Position in the track, drawn over its waveform between the two times. */
public final class SeekBar extends Slider {
    public static final int HEIGHT = 11;
    private static final int BAR_WIDTH = 2;
    private static final int BAR_DISTANCE = 3;

    private final MusicClient client;

    public SeekBar(int x, int y, int width, MusicClient client) {
        super(x, y, width, HEIGHT, Theme.translate("position"), () -> client.player().progress().currentFraction(),
                client.player()::seek, false, 0.05);
        this.client = client;
    }

    private double duration() {
        return client.player().progress().durationSeconds();
    }

    /** Space for one of the times: the length of the track is never shorter than the played part. */
    private int timeWidth() {
        return Math.max(Theme.font().width(Theme.formatTime(duration())), Theme.font().width("0:00")) + 2 * Theme.GAP;
    }

    private int barsX() {
        return getX() + timeWidth();
    }

    private int barsWidth() {
        return width - 2 * timeWidth();
    }

    @Override
    protected double valueAt(double mouseX, double mouseY) {
        return (mouseX - barsX()) / barsWidth();
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        double duration = duration();
        active = client.player().isActive() && duration > 0;
        renderBars(graphics);

        boolean pointing = active && isHovered() && !isDragged() && mouseX >= barsX() && mouseX < barsX() + barsWidth();
        if (pointing) graphics.fill(mouseX, getY(), mouseX + 1, getBottom(), Theme.text());

        // While the mouse is over the bars, the first time tells where a click would lead.
        String played = Theme.formatTime((pointing ? valueAt(mouseX, mouseY) : shownValue()) * duration);
        String total = Theme.formatTime(duration);
        int textY = Theme.centerText(getY(), height);
        Theme.text(graphics, played, getX(), textY, width, pointing || isDragged() ? Theme.accent() : Theme.textMuted());
        Theme.text(graphics, total, getRight() - Theme.font().width(total), textY, width, Theme.textMuted());
    }

    private void renderBars(GuiGraphics graphics) {
        float[] waveform = active ? client.player().current().flatMap(client.waveforms()::get).orElse(null) : null;
        int left = barsX();
        int count = barsWidth() / BAR_DISTANCE;
        double playedBars = shownValue() * count;
        for (int bar = 0; bar < count; bar++) {
            float loudness = waveform == null ? 0 : loudest(waveform, bar, count);
            // Both parts around the middle row are equally high, so quiet music is a straight line.
            int half = Math.round(loudness * (height - 1) / 2);
            int x = left + bar * BAR_DISTANCE;
            int middle = getY() + height / 2;
            int color = active && bar < playedBars ? Theme.accent() : isHot() ? Theme.textDisabled() : Theme.groove();
            graphics.fill(x, middle - half, x + BAR_WIDTH, middle + half + 1, color);
        }
    }

    private static float loudest(float[] waveform, int bar, int count) {
        int start = bar * waveform.length / count;
        int end = Math.max(start + 1, (bar + 1) * waveform.length / count);
        float loudest = 0;
        for (int i = start; i < end; i++) loudest = Math.max(loudest, waveform[i]);
        return loudest;
    }
}
