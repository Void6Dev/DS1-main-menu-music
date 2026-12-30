package com.void2.simplemusicplayer.client.gui;

import com.void2.simplemusicplayer.client.gui.widget.ColorField;
import com.void2.simplemusicplayer.client.gui.widget.ThemedTextField;
import com.void2.simplemusicplayer.config.MusicConfig;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.function.IntConsumer;

/** Picks a color with the mouse or by its hexadecimal code. */
public final class ColorPickerScreen extends ThemedScreen {
    private static final int SIDE_WIDTH = 56;
    private static final int SAMPLE_HEIGHT = 22;
    private static final int SAMPLE_DISTANCE = 38;

    private final int oldColor;
    private final IntConsumer onAccept;
    private int color;
    private boolean updating;

    public ColorPickerScreen(Screen parent, Component title, int color, IntConsumer onAccept) {
        super(title, parent, 210, 152);
        this.oldColor = color;
        this.color = color;
        this.onAccept = onAccept;
    }

    @Override
    protected void buildContent() {
        int fieldBottom = bottom - Theme.CONTROL_HEIGHT - Theme.PADDING;
        ThemedTextField code = new ThemedTextField(right - SIDE_WIDTH, top, SIDE_WIDTH, Theme.translate("color"), 7, this::accept);
        ColorField field = new ColorField(left + 1, top + 1, contentWidth() - SIDE_WIDTH - Theme.PADDING - 2, fieldBottom - top - 2, color, picked -> {
            color = picked;
            updating = true;
            code.setValue(MusicConfig.formatColor(picked));
            updating = false;
        });
        code.setValue(MusicConfig.formatColor(color));
        code.setResponder(text -> {
            // Moving the mark because of its own change would make it jump.
            if (updating || !MusicConfig.isColor(text)) return;
            color = MusicConfig.parseColor(text);
            field.setColor(color);
        });
        addRenderableWidget(field);
        addRenderableWidget(code);
        addAnswers(CommonComponents.GUI_CANCEL, this::onClose, Theme.translate("apply"), this::accept);
    }

    private void accept() {
        onClose();
        onAccept.accept(color);
    }

    @Override
    protected void renderContent(GuiGraphics graphics, int mouseX, int mouseY) {
        int x = right - SIDE_WIDTH;
        int y = top + Theme.CONTROL_HEIGHT + Theme.PADDING;
        renderSample(graphics, Theme.translate("color.new"), x, y, color);
        renderSample(graphics, Theme.translate("color.old"), x, y + SAMPLE_DISTANCE, oldColor);
    }

    private static void renderSample(GuiGraphics graphics, Component label, int x, int y, int color) {
        Theme.text(graphics, label, x, y, SIDE_WIDTH, Theme.textMuted());
        Theme.box(graphics, x, y + 11, SIDE_WIDTH, SAMPLE_HEIGHT, color, Theme.controlBorder());
    }
}
