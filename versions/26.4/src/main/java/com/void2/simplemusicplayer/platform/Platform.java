package com.void2.simplemusicplayer.platform;

import com.mojang.blaze3d.Blaze3D;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.util.Util;
import net.neoforged.fml.loading.FMLPaths;

import java.nio.file.Path;

/** Small things of the game and the mod loader that have moved between the versions. */
public final class Platform {
    private Platform() {}

    /** Time for animations, unrelated to the clock. */
    public static long millis() {
        return Util.getMillis();
    }

    /** Shows a file or a folder in the program the system has for it. */
    public static void open(Path path) {
        Blaze3D.openPath(path);
    }

    public static Path configFolder() {
        return FMLPaths.CONFIGDIR.get();
    }

    /** The open screen, null in the world. */
    public static Screen screen() {
        return Minecraft.getInstance().gui.screen();
    }

    /** @param screen null to return to the world */
    public static void show(Screen screen) {
        Minecraft.getInstance().gui.setScreen(screen);
    }

    /** True while the loading screen covers everything, at the start and while resource packs are loaded again. */
    public static boolean isLoading() {
        return Minecraft.getInstance().gui.overlay() != null;
    }

    /** The controls menu of the game. */
    public static Screen createControls(Screen parent) {
        return new KeyBindsScreen(parent, Minecraft.getInstance().options);
    }

    public static boolean isVisible(AbstractWidget widget) {
        return widget.isVisible();
    }

    public static void setVisible(AbstractWidget widget, boolean visible) {
        widget.setVisible(visible);
    }
}
