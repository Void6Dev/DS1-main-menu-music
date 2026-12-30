package com.void2.simplemusicplayer.client.gui.widget;

import com.void2.simplemusicplayer.client.gui.Icon;
import com.void2.simplemusicplayer.client.gui.Theme;
import com.void2.simplemusicplayer.player.MusicPlayer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;

import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/** The only button of the mod: an icon with a tooltip, or a text label. Its look may follow live state. */
public final class ThemedButton extends AbstractButton {
    private enum Style {
        /** Has no background until the mouse is over it. */
        FLAT,
        SOLID,
        /** Filled with the accent color: what the user most likely wants. */
        PRIMARY,
        /** Underlined while it is highlighted. */
        TAB
    }

    private final Supplier<Icon> icon;
    private final Supplier<Component> label;
    private final Runnable action;
    private Style style;
    private BooleanSupplier highlighted = () -> false;
    private IntSupplier highlightColor = Theme::accent;
    private BooleanSupplier enabled = () -> true;

    private ThemedButton(int width, int height, Style style, Supplier<Icon> icon, Supplier<Component> label, Runnable action) {
        super(0, 0, width, height, label.get());
        this.style = style;
        this.icon = icon;
        this.label = label;
        this.action = action;
        if (icon != null) setTooltip(Tooltip.create(label.get()));
    }

    public static ThemedButton icon(Icon icon, Component label, Runnable action) {
        return icon(() -> icon, () -> label, action);
    }

    public static ThemedButton icon(Supplier<Icon> icon, Supplier<Component> label, Runnable action) {
        return new ThemedButton(Theme.CONTROL_HEIGHT, Theme.CONTROL_HEIGHT, Style.FLAT, icon, label, action);
    }

    public static ThemedButton text(Component label, int width, Runnable action) {
        return text(() -> label, width, action);
    }

    public static ThemedButton text(Supplier<Component> label, int width, Runnable action) {
        return new ThemedButton(width, Theme.CONTROL_HEIGHT, Style.SOLID, null, label, action);
    }

    /** As high as the title bar it belongs to. */
    public static ThemedButton tab(Component label, int width, Runnable action) {
        return new ThemedButton(width, Theme.HEADER_HEIGHT, Style.TAB, null, () -> label, action);
    }

    public static ThemedButton mute(MusicPlayer player) {
        return icon(() -> player.settings().muted() ? Icon.VOLUME_OFF : Icon.VOLUME,
                () -> Theme.translate(player.settings().muted() ? "unmute" : "mute"), player::toggleMute);
    }

    public ThemedButton at(int x, int y) {
        setPosition(x, y);
        return this;
    }

    public ThemedButton flat() {
        style = Style.FLAT;
        return this;
    }

    public ThemedButton solid() {
        style = Style.SOLID;
        return this;
    }

    public ThemedButton primary() {
        style = Style.PRIMARY;
        return this;
    }

    /** Explains a text button in a tooltip. */
    public ThemedButton withHint(Component hint) {
        setTooltip(Tooltip.create(hint));
        return this;
    }

    /** Draws the button in the accent color while the condition holds. */
    public ThemedButton highlightedWhen(BooleanSupplier condition) {
        highlighted = condition;
        return this;
    }

    /** Uses another color than the accent color for {@link #highlightedWhen}. */
    public ThemedButton highlightColor(int color) {
        highlightColor = () -> color;
        return this;
    }

    public ThemedButton enabledWhen(BooleanSupplier condition) {
        enabled = condition;
        active = condition.getAsBoolean();
        return this;
    }

    @Override
    public void onPress() {
        action.run();
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        active = enabled.getAsBoolean();
        Component current = label.get();
        if (!current.equals(getMessage())) {
            setMessage(current);
            if (icon != null) setTooltip(Tooltip.create(current));
        }

        boolean lit = highlighted.getAsBoolean();
        boolean hot = Theme.isHot(this);
        renderBackground(graphics, lit, hot);
        int color = color(lit, hot);
        if (icon != null) {
            Theme.icon(graphics, icon.get(), getX() + (width - Icon.SIZE) / 2, getY() + (height - Icon.SIZE) / 2, color);
        } else {
            Theme.centeredText(graphics, current.getString(), getX() + width / 2, Theme.centerText(getY(), height),
                    width - 2 * Theme.GAP, color);
        }
    }

    private void renderBackground(GuiGraphics graphics, boolean lit, boolean hot) {
        switch (style) {
            case FLAT -> {
                if (hot) Theme.round(graphics, getX(), getY(), width, height, Theme.controlHover());
            }
            case SOLID -> Theme.round(graphics, getX(), getY(), width, height, hot ? Theme.controlHover() : Theme.control());
            case PRIMARY -> Theme.round(graphics, getX(), getY(), width, height,
                    !active ? Theme.control() : hot ? Theme.accentHover() : Theme.accent());
            case TAB -> {
                if (lit) graphics.fill(getX() + Theme.GAP, getBottom() - 1, getRight() - Theme.GAP, getBottom() + 1, Theme.accent());
            }
        }
    }

    private int color(boolean lit, boolean hot) {
        if (!active) return Theme.textDisabled();
        return switch (style) {
            case PRIMARY -> Theme.onAccent();
            case TAB -> lit || hot ? Theme.text() : Theme.textMuted();
            case SOLID -> lit ? highlightColor.getAsInt() : Theme.text();
            case FLAT -> lit ? highlightColor.getAsInt() : hot ? Theme.text() : Theme.textMuted();
        };
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
