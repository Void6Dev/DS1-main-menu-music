package com.void2.simplemusicplayer.platform;

import com.void2.simplemusicplayer.mixin.BossHealthOverlayAccessor;
import com.void2.simplemusicplayer.mixin.ClientLevelAccessor;
import com.void2.simplemusicplayer.mixin.LevelEventHandlerAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;

import java.util.Collection;

/** Questions about the world that every version answers in another way. */
public final class WorldView {
    private WorldView() {}

    public static boolean isBossFight(Minecraft minecraft) {
        return !((BossHealthOverlayAccessor) minecraft.gui.hud.getBossOverlay()).simplemusicplayer$bossBars().isEmpty();
    }

    /** Records in jukeboxes, also those that have ended. */
    public static Collection<SoundInstance> records(Minecraft minecraft) {
        var handler = ((ClientLevelAccessor) minecraft.level).simplemusicplayer$eventHandler();
        return ((LevelEventHandlerAccessor) handler).simplemusicplayer$records().values();
    }

    /** Where the player hears from. */
    public static Vec3 ear(Minecraft minecraft) {
        return minecraft.gameRenderer.mainCamera().position();
    }

    /** True in dimensions where the sun rises and sets. */
    public static boolean hasDays(ClientLevel level) {
        return level.dimensionType().hasSkyLight() && !level.dimensionType().hasFixedTime();
    }

    /** Ticks since the first morning. */
    public static long time(ClientLevel level) {
        return level.getDefaultClockTime();
    }

    public static boolean isSnowy(ClientLevel level, Holder<Biome> biome, BlockPos position) {
        return biome.value().coldEnoughToSnow(position, level.getSeaLevel());
    }

    public static boolean isDesert(Holder<Biome> biome) {
        return biome.is(Tags.Biomes.IS_DESERT);
    }

    public static boolean isSwamp(Holder<Biome> biome) {
        return biome.is(Tags.Biomes.IS_SWAMP);
    }
}
