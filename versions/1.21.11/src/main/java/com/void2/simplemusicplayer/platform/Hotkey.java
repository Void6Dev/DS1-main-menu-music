package com.void2.simplemusicplayer.platform;

import com.mojang.blaze3d.platform.InputConstants;
import com.void2.simplemusicplayer.SimpleMusicPlayer;
import com.void2.simplemusicplayer.client.HotkeyPlace;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.IKeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;

import java.util.List;

/** An entry of the controls menu. */
public final class Hotkey {
    private static final KeyMapping.Category CATEGORY =
            new KeyMapping.Category(Identifier.fromNamespaceAndPath(SimpleMusicPlayer.MODID, "player"));

    private final KeyMapping mapping;

    public Hotkey(String name, HotkeyPlace place, int keyCode) {
        mapping = new KeyMapping("key." + SimpleMusicPlayer.MODID + "." + name, new Context(place),
                InputConstants.Type.KEYSYM, keyCode, CATEGORY);
    }

    private record Context(HotkeyPlace place) implements IKeyConflictContext {
        @Override
        public boolean isActive() {
            return place.isActive();
        }

        @Override
        public boolean conflicts(IKeyConflictContext other) {
            return other instanceof Context context ? place.overlaps(context.place)
                    : place.isInWorld() && other.conflicts(KeyConflictContext.IN_GAME);
        }
    }

    static void registerAll(List<Hotkey> hotkeys, RegisterKeyMappingsEvent event) {
        event.registerCategory(CATEGORY);
        hotkeys.forEach(hotkey -> event.register(hotkey.mapping));
    }

    public Component description() {
        return Component.translatable(mapping.getName());
    }

    /** Name of what to press, with the modifier. */
    public String keyName() {
        return mapping.getTranslatedKeyMessage().getString();
    }

    public boolean hasModifier() {
        return mapping.getKeyModifier() != KeyModifier.NONE;
    }

    /** Code of a single key of the keyboard; that of an unknown key for everything else. */
    public int keyWithoutModifier() {
        boolean plain = !hasModifier() && mapping.getKey().getType() == InputConstants.Type.KEYSYM;
        return plain ? mapping.getKey().getValue() : InputConstants.UNKNOWN.getValue();
    }

    public boolean isDown() {
        return mapping.isDown();
    }

    /** True once for every time the key was pressed in the world. */
    public boolean consumeClick() {
        return mapping.consumeClick();
    }

    /** True if this press of a key belongs to the hotkey and the hotkey works at the moment. */
    public boolean isPressedBy(int keyCode, int scanCode) {
        return mapping.isActiveAndMatches(InputConstants.getKey(new KeyEvent(keyCode, scanCode, 0)));
    }

    /** Makes the game forget that keys are pressed which also belong to one of {@code hotkeys}. */
    public static void silenceOthers(List<Hotkey> hotkeys) {
        for (KeyMapping other : Minecraft.getInstance().options.keyMappings) {
            boolean used = hotkeys.stream().anyMatch(hotkey -> !hotkey.mapping.isUnbound() && hotkey.mapping.getKey().equals(other.getKey()));
            if (!used || other.getKeyConflictContext() instanceof Context) continue;
            while (other.consumeClick()) { }
            other.setDown(false);
        }
    }
}
