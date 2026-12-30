package com.void2.simplemusicplayer.client;

import com.void2.simplemusicplayer.config.Situation;
import com.void2.simplemusicplayer.mixin.BossHealthOverlayAccessor;
import com.void2.simplemusicplayer.mixin.LevelRendererAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;

/** Looks at the world on behalf of the music. */
final class WorldWatcher {
    /** A jukebox is heard up to 64 blocks away, but only quietly at the end. */
    private static final double RECORD_NEAR = 40;
    private static final double RECORD_FAR = 56;
    private static final long DAY_TICKS = 24000;
    /** Monsters come out and beds can be used about between these times. */
    private static final long NIGHT_START = 13000;
    private static final long NIGHT_END = 23000;

    private final Minecraft minecraft;
    private boolean recordHeard;

    WorldWatcher(Minecraft minecraft) {
        this.minecraft = minecraft;
    }

    boolean fits(Situation situation) {
        ClientLevel level = minecraft.level;
        if (level == null || minecraft.player == null) return situation == Situation.MENU;
        BlockPos position = minecraft.player.blockPosition();
        return switch (situation) {
            case MENU -> false;
            case BOSS -> !((BossHealthOverlayAccessor) minecraft.gui.getBossOverlay()).simplemusicplayer$bossBars().isEmpty();
            case NETHER -> level.dimension() == Level.NETHER;
            case END -> level.dimension() == Level.END;
            case CAVE -> level.dimensionType().hasSkyLight() && position.getY() < level.getSeaLevel()
                    && level.getBrightness(LightLayer.SKY, position.above()) == 0;
            case NIGHT -> isNight(level);
            case WORLD -> true;
            default -> fits(situation, level.getBiome(position), position);
        };
    }

    private static boolean isNight(ClientLevel level) {
        long time = Math.floorMod(level.getDayTime(), DAY_TICKS);
        return level.dimensionType().hasSkyLight() && !level.dimensionType().hasFixedTime() && time >= NIGHT_START && time < NIGHT_END;
    }

    /** The biomes themselves are checked as well as the tags: a server without NeoForge does not send all the tags. */
    private static boolean fits(Situation situation, Holder<Biome> biome, BlockPos position) {
        return switch (situation) {
            case OCEAN -> biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_BEACH);
            case SNOW -> biome.value().coldEnoughToSnow(position);
            case DESERT -> biome.is(Biomes.DESERT) || biome.is(Tags.Biomes.IS_DESERT) || biome.is(BiomeTags.IS_BADLANDS);
            case JUNGLE -> biome.is(BiomeTags.IS_JUNGLE);
            case SWAMP -> biome.is(Biomes.SWAMP) || biome.is(Biomes.MANGROVE_SWAMP) || biome.is(Tags.Biomes.IS_SWAMP);
            case MOUNTAIN -> biome.is(BiomeTags.IS_MOUNTAIN) || biome.is(BiomeTags.IS_HILL);
            case FOREST -> biome.is(BiomeTags.IS_FOREST) || biome.is(BiomeTags.IS_TAIGA);
            default -> false;
        };
    }

    /** True while a jukebox plays nearby and can be heard. */
    boolean isRecordHeard() {
        boolean audible = minecraft.level != null && minecraft.options.getSoundSourceVolume(SoundSource.RECORDS) > 0
                && minecraft.options.getSoundSourceVolume(SoundSource.MASTER) > 0;
        double distance = audible ? distanceToRecord() : Double.POSITIVE_INFINITY;
        // Between the two limits nothing changes, so walking there does not switch the music on and off.
        recordHeard = distance < (recordHeard ? RECORD_FAR : RECORD_NEAR);
        return recordHeard;
    }

    private double distanceToRecord() {
        Vec3 ear = minecraft.gameRenderer.getMainCamera().getPosition();
        return ((LevelRendererAccessor) minecraft.levelRenderer).simplemusicplayer$records().values().stream()
                .filter(minecraft.getSoundManager()::isActive)
                .mapToDouble(record -> ear.distanceTo(new Vec3(record.getX(), record.getY(), record.getZ())))
                .min().orElse(Double.POSITIVE_INFINITY);
    }
}
