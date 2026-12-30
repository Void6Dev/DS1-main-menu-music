package com.void2.simplemusicplayer.platform;

import com.void2.simplemusicplayer.SimpleMusicPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;

/** What Forge calls, also on a dedicated server. There the mod does nothing, so nothing of the client may be named here. */
@Mod(SimpleMusicPlayer.MODID)
public final class ModEntry {
    public ModEntry() {
        if (FMLEnvironment.dist == Dist.CLIENT) ClientEntry.register();
    }
}
