package com.void2.simplemusicplayer.mixin;

import com.void2.simplemusicplayer.client.GameAssets;
import net.minecraft.client.main.GameConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.File;

/**
 * The game forgets where its assets are once it has started, but the player needs them to find the soundtrack. This is
 * the place where they are known first; in some versions the mod starts before the game itself has read them.
 */
@Mixin(GameConfig.FolderData.class)
abstract class FolderDataMixin {
    @Inject(method = "<init>", at = @At("TAIL"))
    private void simplemusicplayer$rememberAssets(File game, File resourcePacks, File assets, String assetIndex, CallbackInfo callback) {
        GameAssets.remember(assets.toPath(), assetIndex);
    }
}
