package com.void2.simplemusicplayer;

import com.void2.simplemusicplayer.client.Keybind;
import com.void2.simplemusicplayer.client.MusicClient;
import com.void2.simplemusicplayer.client.gui.SettingsScreen;
import com.void2.simplemusicplayer.config.MusicConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.sound.SoundEngineLoadEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/** Entry point. The mod exists only on the client, a dedicated server never loads this class. */
@Mod(value = SimpleMusicPlayer.MODID, dist = Dist.CLIENT)
public final class SimpleMusicPlayer {
    public static final String MODID = "simplemusicplayer";

    /** Created once the config is loaded; null before that. */
    private MusicClient client;

    public SimpleMusicPlayer(IEventBus modBus, ModContainer container) {
        MusicConfig.migrateOldFile();
        container.registerConfig(ModConfig.Type.CLIENT, MusicConfig.SPEC);
        container.registerExtensionPoint(IConfigScreenFactory.class, (mod, parent) -> new SettingsScreen(parent, client));

        modBus.addListener(RegisterKeyMappingsEvent.class, Keybind::registerAll);
        modBus.addListener(FMLClientSetupEvent.class, event ->
                event.enqueueWork(() -> client = MusicClient.start(Minecraft.getInstance())));
        modBus.addListener(SoundEngineLoadEvent.class, event -> {
            if (client != null) client.player().reopenOutput();
        });
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
