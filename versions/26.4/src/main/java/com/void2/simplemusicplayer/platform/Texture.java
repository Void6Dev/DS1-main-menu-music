package com.void2.simplemusicplayer.platform;

import com.mojang.blaze3d.platform.NativeImage;
import com.void2.simplemusicplayer.SimpleMusicPlayer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

/** Something a {@link Canvas} can draw. */
public final class Texture {
    final Identifier id;
    /** Null for a sprite. */
    private final TextureResources uploaded;

    private Texture(Identifier id, TextureResources uploaded) {
        this.id = id;
        this.uploaded = uploaded;
    }

    private static Identifier createId(String path) {
        return Identifier.fromNamespaceAndPath(SimpleMusicPlayer.MODID, path);
    }

    /** @param path of a file in {@code textures/gui/sprites}, without its ending */
    public static Texture sprite(String path) {
        return new Texture(createId(path), null);
    }

    /** Hands a picture over to the graphics card. The name must not be in use. */
    public static Texture upload(String name, NativeImage image) {
        Identifier id = createId(name);
        // The game copies the picture at once and has no use for it any more.
        try (image) {
            TextureResources uploaded = TextureResources.from2dImage(id::toString, image);
            Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(uploaded));
            return new Texture(id, uploaded);
        }
    }

    /** Frees an uploaded picture. */
    public void release() {
        Minecraft.getInstance().getTextureManager().release(id);
        // The game leaves this to the one who has created it.
        uploaded.close();
    }

    /** @return ARGB */
    public static int pixel(NativeImage image, int x, int y) {
        return image.getPixel(x, y);
    }
}
