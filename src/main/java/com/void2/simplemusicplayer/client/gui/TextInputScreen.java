package com.void2.simplemusicplayer.client.gui;

import com.void2.simplemusicplayer.client.gui.widget.ThemedTextField;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

/** Asks for one line of text, for example a name. */
public final class TextInputScreen extends ThemedScreen {
    private static final int MAX_LENGTH = 200;

    private final Consumer<String> onAccept;
    private String text;

    /** @param onAccept gets the text without spaces around it, never an empty one */
    public TextInputScreen(Screen parent, Component title, String initial, Consumer<String> onAccept) {
        super(title, parent, 220, 70);
        this.text = initial;
        this.onAccept = onAccept;
    }

    @Override
    protected void buildContent() {
        ThemedTextField field = new ThemedTextField(left, top, contentWidth(), getTitle(), MAX_LENGTH, this::accept);
        field.setValue(text);
        field.setResponder(changed -> text = changed);
        addRenderableWidget(field);
        setInitialFocus(field);
        addAnswers(CommonComponents.GUI_CANCEL, this::onClose, CommonComponents.GUI_DONE, this::accept);
    }

    private void accept() {
        if (text.isBlank()) return;
        onClose();
        onAccept.accept(text.strip());
    }
}
