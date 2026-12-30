package com.void2.simplemusicplayer.client.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

/** Asks before doing something. Returns to the parent screen with either answer. */
public final class QuestionScreen extends ThemedScreen {
    private static final int LINE_HEIGHT = 11;

    private final Component question;
    private final Component acceptLabel;
    private final Runnable onAccept;
    private List<FormattedCharSequence> lines = List.of();

    public QuestionScreen(Screen parent, Component title, Component question, Component acceptLabel, Runnable onAccept) {
        super(title, parent, 250, 220);
        this.question = question;
        this.acceptLabel = acceptLabel;
        this.onAccept = onAccept;
    }

    @Override
    protected int wantedHeight(int contentWidth) {
        return Theme.HEADER_HEIGHT + font.split(question, contentWidth).size() * LINE_HEIGHT + Theme.CONTROL_HEIGHT + 3 * Theme.PADDING;
    }

    @Override
    protected void buildContent() {
        lines = font.split(question, contentWidth());
        addAnswers(CommonComponents.GUI_CANCEL, this::onClose, acceptLabel, () -> {
            onClose();
            onAccept.run();
        });
    }

    @Override
    protected void renderContent(GuiGraphics graphics, int mouseX, int mouseY) {
        int y = top;
        for (FormattedCharSequence line : lines) {
            graphics.drawString(font, line, left, y, Theme.text(), false);
            y += LINE_HEIGHT;
        }
    }
}
