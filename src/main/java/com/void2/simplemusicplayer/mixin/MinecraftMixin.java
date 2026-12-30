package com.void2.simplemusicplayer.mixin;

import com.void2.simplemusicplayer.client.GameAssets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.main.GameConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The game forgets where its assets are once it has started, but the player needs them to find the soundtrack. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
    @Inject(method = "<init>", at = @At("TAIL"))
    private void simplemusicplayer$rememberAssets(GameConfig config, CallbackInfo callback) {
        GameAssets.remember(config.location.assetDirectory.toPath(), config.location.assetIndex);
    }
}
