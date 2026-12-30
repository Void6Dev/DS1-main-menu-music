package com.void2.simplemusicplayer.client.gui;

import com.void2.simplemusicplayer.audio.EqualizerPreset;
import com.void2.simplemusicplayer.audio.EqualizerSettings;
import com.void2.simplemusicplayer.client.gui.widget.ContextMenu;
import com.void2.simplemusicplayer.client.gui.widget.GainSlider;
import com.void2.simplemusicplayer.client.gui.widget.ThemedButton;
import com.void2.simplemusicplayer.client.gui.widget.ThemedSlider;
import com.void2.simplemusicplayer.client.gui.widget.ThemedToggle;
import com.void2.simplemusicplayer.player.MusicPlayer;
import com.void2.simplemusicplayer.player.PlayerSettings;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.Arrays;
import java.util.Locale;
import java.util.function.UnaryOperator;

/** Equalizer and playback speed. Everything is heard at once. */
public final class SoundScreen extends ThemedScreen {
    private static final int RESET_WIDTH = 24;
    private static final float SPEED_RANGE = PlayerSettings.MAX_SPEED - PlayerSettings.MIN_SPEED;

    private final MusicPlayer player;
    private int presetY;
    private int speedY;
    private int speedLabelWidth;

    public SoundScreen(Screen parent, MusicPlayer player) {
        super(Theme.translate("sound"), parent, 312, 172);
        this.player = player;
    }

    private EqualizerSettings equalizer() {
        return player.settings().equalizer();
    }

    private void change(UnaryOperator<EqualizerSettings> change) {
        player.setEqualizer(change.apply(equalizer()));
    }

    @Override
    protected void buildContent() {
        presetY = top;
        speedY = bottom - Theme.CONTROL_HEIGHT;
        int half = (contentWidth() - Theme.PADDING) / 2;
        addRenderableWidget(new ThemedToggle(left, top, half, Theme.translate("equalizer"), Theme.translate("equalizer.tooltip"),
                () -> equalizer().enabled(), on -> change(settings -> settings.withEnabled(on))));
        addRenderableWidget(ThemedButton.text(this::presetName, half, this::openPresets)
                .withHint(Theme.translate("equalizer.preset")).at(right - half, top));
        buildSliders(top + Theme.CONTROL_HEIGHT + Theme.PADDING, speedY - Theme.PADDING);
        buildSpeed();
    }

    private void buildSliders(int y, int sliderBottom) {
        int bands = EqualizerSettings.BANDS.size();
        // The first slider changes the whole signal and stands a bit apart.
        int width = (contentWidth() - Theme.PADDING) / (bands + 1);
        int height = sliderBottom - y;
        addRenderableWidget(new GainSlider(left, y, width, height, Theme.translate("equalizer.preamp"), () -> equalizer().preamp(),
                gain -> change(settings -> settings.withEnabled(true).withPreamp((float) gain)), () -> equalizer().enabled()));
        for (int i = 0; i < bands; i++) {
            int band = i;
            int frequency = EqualizerSettings.BANDS.get(band);
            Component label = Component.literal(frequency < 1000 ? String.valueOf(frequency) : frequency / 1000 + "k");
            addRenderableWidget(new GainSlider(right - (bands - band) * width, y, width, height, label, () -> equalizer().gains().get(band),
                    gain -> change(settings -> settings.withEnabled(true).withGain(band, (float) gain)), () -> equalizer().enabled()));
        }
    }

    private void buildSpeed() {
        speedLabelWidth = font.width(Theme.translate("speed")) + Theme.PADDING;
        int sliderX = left + speedLabelWidth;
        addRenderableWidget(new ThemedSlider(sliderX, speedY, right - RESET_WIDTH - Theme.GAP - sliderX, Theme.translate("speed"),
                () -> (player.settings().speed() - PlayerSettings.MIN_SPEED) / SPEED_RANGE,
                value -> player.setSpeed(Math.round((PlayerSettings.MIN_SPEED + value * SPEED_RANGE) * 20) / 20f),
                () -> "%.2f×".formatted(player.settings().speed()), "0.00×"));
        addRenderableWidget(ThemedButton.text(Component.literal("1×"), RESET_WIDTH, () -> player.setSpeed(1f))
                .withHint(Theme.translate("speed.reset")).highlightedWhen(() -> player.settings().speed() == 1f)
                .at(right - RESET_WIDTH, speedY));
    }

    private Component presetName() {
        return EqualizerPreset.matching(equalizer()).map(SoundScreen::nameOf).orElseGet(() -> Theme.translate("equalizer.preset.custom"));
    }

    private void openPresets() {
        openMenu(left + (contentWidth() + Theme.PADDING) / 2, presetY + Theme.CONTROL_HEIGHT, Arrays.stream(EqualizerPreset.values())
                .map(preset -> new ContextMenu.Item(nameOf(preset), () -> change(settings -> settings.withPreset(preset)))).toList());
    }

    private static Component nameOf(EqualizerPreset preset) {
        return Theme.translate("equalizer.preset." + preset.name().toLowerCase(Locale.ROOT));
    }

    @Override
    protected void renderContent(GuiGraphics graphics, int mouseX, int mouseY) {
        Theme.text(graphics, Theme.translate("speed"), left, Theme.centerText(speedY, Theme.CONTROL_HEIGHT), speedLabelWidth, Theme.text());
    }
}
