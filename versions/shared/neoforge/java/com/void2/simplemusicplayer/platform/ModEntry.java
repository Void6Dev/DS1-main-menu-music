package com.void2.simplemusicplayer.platform;

import com.void2.simplemusicplayer.SimpleMusicPlayer;
import com.void2.simplemusicplayer.client.Keybind;
import com.void2.simplemusicplayer.config.MusicConfig;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.sound.SoundEngineLoadEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/** What NeoForge calls. The mod exists only on the client, a dedicated server never loads this class. */
@Mod(value = SimpleMusicPlayer.MODID, dist = Dist.CLIENT)
public final class ModEntry {
    public ModEntry(IEventBus modBus, ModContainer container) {
        SimpleMusicPlayer.prepare();
        MusicConfig.FILE.register(container);
        container.registerExtensionPoint(IConfigScreenFactory.class, (mod, parent) -> SimpleMusicPlayer.createSettings(parent));

        modBus.addListener(RegisterKeyMappingsEvent.class, event -> Hotkey.registerAll(Keybind.hotkeys(), event));
        modBus.addListener(FMLClientSetupEvent.class, event -> event.enqueueWork(SimpleMusicPlayer::start));
        modBus.addListener(SoundEngineLoadEvent.class, event -> SimpleMusicPlayer.onSoundEngineLoaded());
    }
}
