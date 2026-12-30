package com.void2.simplemusicplayer.platform;

import com.mojang.blaze3d.platform.NativeImage;
import com.void2.simplemusicplayer.SimpleMusicPlayer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/** Something a {@link Canvas} can draw. */
public final class Texture {
    final Identifier id;

    private Texture(String path) {
        id = Identifier.fromNamespaceAndPath(SimpleMusicPlayer.MODID, path);
    }

    /** @param path of a file in {@code textures/gui/sprites}, without its ending */
    public static Texture sprite(String path) {
        return new Texture(path);
    }

    /** Hands a picture over to the graphics card. The name must not be in use. */
    public static Texture upload(String name, NativeImage image) {
        Texture texture = new Texture(name);
        Minecraft.getInstance().getTextureManager().register(texture.id, new DynamicTexture(texture.id::toString, image));
        return texture;
    }

    /** Frees an uploaded picture. */
    public void release() {
        Minecraft.getInstance().getTextureManager().release(id);
    }

    /** @return ARGB */
    public static int pixel(NativeImage image, int x, int y) {
        return image.getPixel(x, y);
    }
}
