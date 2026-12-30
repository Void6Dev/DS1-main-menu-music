package com.void2.simplemusicplayer.client.gui;

import com.void2.simplemusicplayer.SimpleMusicPlayer;
import net.minecraft.resources.ResourceLocation;

import java.util.Locale;

/** White 12x12 sprites from {@code textures/gui/sprites/icon}, tinted when drawn. Named like their files. */
public enum Icon {
    BLOCK, CLOSE, DOTS, DOWNLOAD, EQUALIZER, FOLDER, HEART, HELP, MUSIC, NEXT, PAUSE, PLAY, PLUS, PREVIOUS, QUEUE, REPEAT,
    REPEAT_ONE, SETTINGS, SHUFFLE, STAR, STAR_ON, STOP, VOLUME, VOLUME_OFF;

    public static final int SIZE = 12;

    final ResourceLocation sprite = SimpleMusicPlayer.id("icon/" + name().toLowerCase(Locale.ROOT));
}
