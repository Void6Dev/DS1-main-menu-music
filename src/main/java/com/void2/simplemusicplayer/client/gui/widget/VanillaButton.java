package com.void2.simplemusicplayer.client.gui.widget;

import com.void2.simplemusicplayer.SimpleMusicPlayer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.function.Supplier;

/**
 * A button for the screens of the game itself. It has the background of Minecraft, also the one of a resource pack, and
 * an icon in the style of the language button beside it. The icon and the label may follow live state.
 */
public final class VanillaButton extends Button {
    /** Colored 15x15 sprites from {@code textures/gui/sprites/menu}. */
    public enum Picture {
        NOTE("note"),
        NOTE_PLAYING("note_playing"),
        SOUND_ON("sound_on"),
        SOUND_OFF("sound_off");

        private final ResourceLocation sprite;

        Picture(String file) {
            sprite = SimpleMusicPlayer.id("menu/" + file);
        }
    }

    public static final int SIZE = 20;
    private static final int PICTURE_SIZE = 15;

    private final Supplier<Picture> picture;
    private final Supplier<Component> label;

    public VanillaButton(int x, int y, Supplier<Picture> picture, Supplier<Component> label, Runnable action) {
        super(x, y, SIZE, SIZE, label.get(), button -> action.run(), DEFAULT_NARRATION);
        this.picture = picture;
        this.label = label;
        setTooltip(Tooltip.create(label.get()));
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        Component current = label.get();
        if (!current.equals(getMessage())) {
            setMessage(current);
            setTooltip(Tooltip.create(current));
        }
        super.renderWidget(graphics, mouseX, mouseY, partialTick);
        // Rounded like in the vanilla buttons, so the icons are on one line with theirs.
        graphics.blitSprite(picture.get().sprite, getX() + width / 2 - PICTURE_SIZE / 2, getY() + height / 2 - PICTURE_SIZE / 2,
                PICTURE_SIZE, PICTURE_SIZE);
    }

    /** The label is only for the tooltip and the narrator. */
    @Override
    public void renderString(GuiGraphics graphics, Font font, int color) {}
}
