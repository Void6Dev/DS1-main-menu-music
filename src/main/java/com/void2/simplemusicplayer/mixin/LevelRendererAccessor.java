package com.void2.simplemusicplayer.mixin;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

/** Records in jukeboxes. A record stays in the map after it has ended, until somebody takes it out. */
@Mixin(LevelRenderer.class)
public interface LevelRendererAccessor {
    @Accessor("playingJukeboxSongs")
    Map<BlockPos, SoundInstance> simplemusicplayer$records();
}
