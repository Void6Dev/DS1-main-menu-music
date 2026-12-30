package com.void2.simplemusicplayer.platform;

import com.mojang.blaze3d.platform.NativeImage;
import com.void2.simplemusicplayer.SimpleMusicPlayer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/** Something a {@link Canvas} can draw. */
public final class Texture {
    final ResourceLocation id;

    private Texture(String path) {
        id = new ResourceLocation(SimpleMusicPlayer.MODID, path);
    }

    /** @param path of a file in {@code textures/gui/sprites}, without its ending */
    public static Texture sprite(String path) {
        return new Texture("textures/gui/sprites/" + path + ".png");
    }

    /** Hands a picture over to the graphics card. The name must not be in use. */
    public static Texture upload(String name, NativeImage image) {
        Texture texture = new Texture(name);
        Minecraft.getInstance().getTextureManager().register(texture.id, new DynamicTexture(image));
        return texture;
    }

    /** Frees an uploaded picture. */
    public void release() {
        Minecraft.getInstance().getTextureManager().release(id);
    }

    /** @return ARGB */
    public static int pixel(NativeImage image, int x, int y) {
        int abgr = image.getPixelRGBA(x, y);
        return abgr & 0xFF00FF00 | (abgr & 0xFF) << 16 | abgr >> 16 & 0xFF;
    }
}
