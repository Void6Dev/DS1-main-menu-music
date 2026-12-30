package com.void2.simplemusicplayer.platform;

import com.void2.simplemusicplayer.SimpleMusicPlayer;
import com.void2.simplemusicplayer.client.Keybind;
import com.void2.simplemusicplayer.config.MusicConfig;
import net.minecraftforge.client.ConfigScreenHandler.ConfigScreenFactory;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.sound.SoundEngineLoadEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

final class ClientEntry {
    private ClientEntry() {}

    static void register() {
        SimpleMusicPlayer.prepare();
        MusicConfig.FILE.register(ModLoadingContext.get());
        ModLoadingContext.get().registerExtensionPoint(ConfigScreenFactory.class,
                () -> new ConfigScreenFactory((minecraft, parent) -> SimpleMusicPlayer.createSettings(parent)));

        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        modBus.addListener(EventPriority.NORMAL, false, RegisterKeyMappingsEvent.class,
                event -> Hotkey.registerAll(Keybind.hotkeys(), event));
        modBus.addListener(EventPriority.NORMAL, false, FMLClientSetupEvent.class,
                event -> event.enqueueWork(SimpleMusicPlayer::start));
        modBus.addListener(EventPriority.NORMAL, false, SoundEngineLoadEvent.class,
                event -> SimpleMusicPlayer.onSoundEngineLoaded());
    }
}
