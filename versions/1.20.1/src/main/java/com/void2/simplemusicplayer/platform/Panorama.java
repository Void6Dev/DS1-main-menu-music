package com.void2.simplemusicplayer.platform;

import com.mojang.blaze3d.systems.RenderSystem;
import com.void2.simplemusicplayer.mixin.TitleScreenAccessor;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.PanoramaRenderer;
import net.minecraft.resources.ResourceLocation;

/** The view behind the main menu. The game itself only draws it there and has dirt behind all other screens. */
final class Panorama {
    private static final ResourceLocation OVERLAY = new ResourceLocation("textures/gui/title/background/panorama_overlay.png");
    private static final int OVERLAY_WIDTH = 16;
    private static final int OVERLAY_HEIGHT = 128;

    private static PanoramaRenderer renderer = new PanoramaRenderer(TitleScreen.CUBE_MAP);

    private Panorama() {}

    /** Goes on turning from where the main menu was. */
    static void continueFrom(TitleScreen screen) {
        renderer = ((TitleScreenAccessor) screen).simplemusicplayer$panorama();
    }

    static void draw(GuiGraphics graphics, int width, int height, float partialTick) {
        renderer.render(partialTick, 1f);
        RenderSystem.enableBlend();
        graphics.blit(OVERLAY, 0, 0, width, height, 0f, 0f, OVERLAY_WIDTH, OVERLAY_HEIGHT, OVERLAY_WIDTH, OVERLAY_HEIGHT);
    }
}
