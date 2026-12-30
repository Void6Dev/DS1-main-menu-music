package com.void2.simplemusicplayer.mixin;

import com.void2.simplemusicplayer.platform.GameEvents;
import net.minecraft.client.sounds.MusicManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Forge has no event yet that decides about the music of the game. */
@Mixin(MusicManager.class)
abstract class MusicManagerMixin {
    @Shadow
    private int nextSongDelay;

    @Shadow
    public abstract void stopPlaying();

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void simplemusicplayer$silence(CallbackInfo callback) {
        if (!GameEvents.isGameMusicSilenced()) return;
        stopPlaying();
        // So that the music starts at once when it may play again.
        nextSongDelay = 0;
        callback.cancel();
    }
}
