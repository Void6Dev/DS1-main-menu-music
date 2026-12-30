package com.void2.simplemusicplayer.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.void2.simplemusicplayer.SimpleMusicPlayer;
import com.void2.simplemusicplayer.client.gui.PausePanel;
import com.void2.simplemusicplayer.client.gui.ThemedScreen;
import com.void2.simplemusicplayer.player.MusicPlayer;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.settings.IKeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;

import java.util.Arrays;
import java.util.Comparator;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * All hotkeys; the user can change them in the controls menu. A new constant (and its translation) is enough to add
 * another one. The names and default keys are the same since version 1.0.0, so nobody loses their bindings.
 */
public enum Keybind {
    PLAY_PAUSE(Scope.PLAYER_AND_HUD, InputConstants.KEY_SPACE, client -> client.player().togglePlay()),
    NEXT_TRACK(Scope.PLAYER_AND_HUD, InputConstants.KEY_UP, client -> client.player().next()),
    PREVIOUS_TRACK(Scope.PLAYER_AND_HUD, InputConstants.KEY_DOWN, client -> client.player().previous()),
    MUTE(Scope.PLAYER_AND_HUD, InputConstants.KEY_M, client -> client.player().toggleMute()),
    SEEK_BACK(Scope.PLAYER, InputConstants.KEY_LEFT, client -> client.player().seekBy(-10)),
    SEEK_FORWARD(Scope.PLAYER, InputConstants.KEY_RIGHT, client -> client.player().seekBy(10)),
    SHUFFLE(Scope.PLAYER, InputConstants.KEY_S, client -> client.player().toggleShuffle()),
    REPEAT(Scope.PLAYER, InputConstants.KEY_R, client -> client.player().cycleRepeat()),
    QUICK_HUD(Scope.WORLD, InputConstants.KEY_GRAVE, client -> { }),
    VOLUME_UP(Scope.HUD, InputConstants.KEY_RIGHT, client -> changeVolume(client.player(), 0.05f)),
    VOLUME_DOWN(Scope.HUD, InputConstants.KEY_LEFT, client -> changeVolume(client.player(), -0.05f)),
    OPEN_PLAYER(Scope.WORLD, InputConstants.UNKNOWN.getValue(), MusicClient::togglePlayerScreen),
    STOP(Scope.ANYWHERE, InputConstants.UNKNOWN.getValue(), client -> client.player().stop());

    /** Where a hotkey works. */
    public enum Scope implements IKeyConflictContext {
        /** Screens of the mod and the panel in the pause menu. */
        PLAYER(true, false, false),
        /** While the quick controls are shown. */
        HUD(false, true, false),
        PLAYER_AND_HUD(true, true, false),
        /** In the world, without any screen. */
        WORLD(false, false, true),
        ANYWHERE(true, true, true);

        private final boolean player;
        private final boolean hud;
        private final boolean world;

        Scope(boolean player, boolean hud, boolean world) {
            this.player = player;
            this.hud = hud;
            this.world = world;
        }

        @Override
        public boolean isActive() {
            Screen screen = Minecraft.getInstance().screen;
            return screen != null ? player && acceptsHotkeys(screen) : world || hud && isHudOpen();
        }

        @Override
        public boolean conflicts(IKeyConflictContext other) {
            return other instanceof Scope scope
                    ? player && scope.player || hud && scope.hud || world && scope.world
                    : world && other.conflicts(KeyConflictContext.IN_GAME);
        }
    }

    /** True while the user walks through the widgets with the keyboard; then the keys belong to the focused one. */
    private static boolean navigating;

    private static final String CATEGORY = "key.categories." + SimpleMusicPlayer.MODID;

    private final Scope scope;
    private final KeyMapping mapping;
    private final Consumer<MusicClient> action;

    Keybind(Scope scope, int key, Consumer<MusicClient> action) {
        this.scope = scope;
        this.mapping = new KeyMapping("key." + SimpleMusicPlayer.MODID + "." + name().toLowerCase(Locale.ROOT),
                scope, InputConstants.Type.KEYSYM, key, Keybind.CATEGORY);
        this.action = action;
    }

    public Scope scope() {
        return scope;
    }

    public Component description() {
        return Component.translatable(mapping.getName());
    }

    /** What to press, short enough for a hint. */
    public String keyName() {
        if (mapping.getKeyModifier() == KeyModifier.NONE && mapping.getKey().getType() == InputConstants.Type.KEYSYM) {
            switch (mapping.getKey().getValue()) {
                case InputConstants.KEY_LEFT: return "←";
                case InputConstants.KEY_RIGHT: return "→";
                case InputConstants.KEY_UP: return "↑";
                case InputConstants.KEY_DOWN: return "↓";
                default: break;
            }
        }
        return mapping.getTranslatedKeyMessage().getString();
    }

    public static boolean isHudOpen() {
        return QUICK_HUD.mapping.isDown() && Minecraft.getInstance().screen == null;
    }

    public static void registerAll(RegisterKeyMappingsEvent event) {
        for (Keybind keybind : values()) event.register(keybind.mapping);
    }

    static void listen(IEventBus gameBus, MusicClient client) {
        // Runs before the game itself looks at the keys that were pressed.
        gameBus.addListener(ClientTickEvent.Pre.class, event -> {
            for (Keybind keybind : values()) {
                while (keybind.mapping.consumeClick()) {
                    if (client.isEnabled()) keybind.action.accept(client);
                }
            }
            if (client.isEnabled() && isHudOpen()) silenceVanillaKeys();
        });
        // The game does not count key presses while a screen is open.
        gameBus.addListener(ScreenEvent.KeyPressed.Pre.class, event -> {
            if (event.getKeyCode() == InputConstants.KEY_TAB) navigating = true;
            if (client.isEnabled() && press(event.getKeyCode(), event.getScanCode(), client)) event.setCanceled(true);
        });
        gameBus.addListener(ScreenEvent.MouseButtonPressed.Pre.class, event -> navigating = false);
        gameBus.addListener(ScreenEvent.Opening.class, event -> navigating = false);
    }

    /** While the quick controls are open, Space must not make the player jump as well. */
    private static void silenceVanillaKeys() {
        for (KeyMapping other : Minecraft.getInstance().options.keyMappings) {
            boolean used = Arrays.stream(values()).anyMatch(keybind ->
                    keybind.scope.hud && !keybind.mapping.isUnbound() && keybind.mapping.getKey().equals(other.getKey()));
            if (!used || Arrays.stream(values()).anyMatch(keybind -> keybind.mapping == other)) continue;
            while (other.consumeClick()) { }
            other.setDown(false);
        }
    }

    private static boolean acceptsHotkeys(Screen screen) {
        if (navigating && screen.getFocused() != null) return false;
        return screen instanceof ThemedScreen themed ? !themed.isTyping() : PausePanel.isShownOn(screen);
    }

    private static boolean press(int keyCode, int scanCode, MusicClient client) {
        InputConstants.Key key = InputConstants.getKey(keyCode, scanCode);
        // A binding without a modifier also matches while one is held, so "Alt+M" has to win over "M".
        Optional<Keybind> pressed = Arrays.stream(values())
                .filter(keybind -> keybind.mapping.isActiveAndMatches(key))
                .min(Comparator.comparing(keybind -> keybind.mapping.getKeyModifier() == KeyModifier.NONE));
        pressed.ifPresent(keybind -> keybind.action.accept(client));
        return pressed.isPresent();
    }

    private static void changeVolume(MusicPlayer player, float change) {
        player.setVolume(player.settings().volume() + change);
    }
}
