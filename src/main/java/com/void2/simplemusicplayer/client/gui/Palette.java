package com.void2.simplemusicplayer.client.gui;

import com.void2.simplemusicplayer.Java17;

/**
 * Every color of the interface, derived from the three the user chooses. All values are ARGB.
 *
 * @param scrim     dims whatever is behind a screen of the mod
 * @param inset     background of the parts of a panel that lie deeper: the side bar, the bar of the player
 * @param control   background of buttons and fields
 * @param groove    the empty part of sliders and progress bars
 * @param selection background of the chosen row
 * @param onAccent  text and icons on the accent color
 */
record Palette(int scrim, int panel, int panelBorder, int inset, int control, int controlHover, int controlBorder, int groove,
               int accent, int accentHover, int accentDim, int selection, int onAccent, int text, int textMuted, int textDisabled) {
    static Palette of(int accent, int panel, int text) {
        // Lighter shades stand out on a dark panel, darker ones on a light panel.
        int direction = brightness(panel) < 128 ? 1 : -1;
        return new Palette(
                withAlpha(shade(panel, -8), 0x90),
                withAlpha(panel, 0xF4),
                shade(panel, 26 * direction),
                shade(panel, -6),
                shade(panel, 18 * direction),
                shade(panel, 32 * direction),
                shade(panel, 28 * direction),
                shade(panel, 44 * direction),
                accent,
                mix(accent, 0xFFFFFF, 0.2f),
                mix(accent, panel, 0.5f),
                mix(accent, panel, 0.8f),
                brightness(accent) < 150 ? 0xFFFFFFFF : 0xFF101010,
                text,
                mix(text, panel, 0.4f),
                mix(text, panel, 0.65f));
    }

    private static int brightness(int color) {
        return (299 * channel(color, 16) + 587 * channel(color, 8) + 114 * channel(color, 0)) / 1000;
    }

    private static int channel(int color, int shift) {
        return color >> shift & 0xFF;
    }

    private static int shade(int color, int change) {
        int result = 0xFF;
        for (int shift = 16; shift >= 0; shift -= 8) result = result << 8 | Java17.clamp(channel(color, shift) + change, 0, 255);
        return result;
    }

    static int mix(int first, int second, float secondPart) {
        int result = 0xFF;
        for (int shift = 16; shift >= 0; shift -= 8) {
            result = result << 8 | Math.round(channel(first, shift) * (1 - secondPart) + channel(second, shift) * secondPart);
        }
        return result;
    }

    static int withAlpha(int color, int alpha) {
        return alpha << 24 | color & 0xFFFFFF;
    }
}
