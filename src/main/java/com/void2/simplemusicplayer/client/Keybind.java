package com.void2.simplemusicplayer.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.void2.simplemusicplayer.client.gui.PausePanel;
import com.void2.simplemusicplayer.client.gui.ThemedScreen;
import com.void2.simplemusicplayer.platform.GameEvents;
import com.void2.simplemusicplayer.platform.Hotkey;
import com.void2.simplemusicplayer.platform.Platform;
import com.void2.simplemusicplayer.player.MusicPlayer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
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
    public enum Scope implements HotkeyPlace {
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
            Screen screen = Platform.screen();
            return screen != null ? player && acceptsHotkeys(screen) : world || hud && isHudOpen();
        }

        @Override
        public boolean overlaps(HotkeyPlace other) {
            return other instanceof Scope scope && (player && scope.player || hud && scope.hud || world && scope.world);
        }

        @Override
        public boolean isInWorld() {
            return world;
        }
    }

    /** True while the user walks through the widgets with the keyboard; then the keys belong to the focused one. */
    private static boolean navigating;

    /** While the quick controls are open, Space must not make the player jump as well. */
    private static final List<Hotkey> HUD_KEYS = Arrays.stream(values()).filter(keybind -> keybind.scope.hud).map(keybind -> keybind.hotkey).toList();

    private final Scope scope;
    private final Hotkey hotkey;
    private final Consumer<MusicClient> action;

    Keybind(Scope scope, int key, Consumer<MusicClient> action) {
        this.scope = scope;
        this.hotkey = new Hotkey(name().toLowerCase(Locale.ROOT), scope, key);
        this.action = action;
    }

    public Scope scope() {
        return scope;
    }

    public static List<Hotkey> hotkeys() {
        return Arrays.stream(values()).map(keybind -> keybind.hotkey).toList();
    }

    public Component description() {
        return hotkey.description();
    }

    /** What to press, short enough for a hint. */
    public String keyName() {
        return switch (hotkey.keyWithoutModifier()) {
            case InputConstants.KEY_LEFT -> "←";
            case InputConstants.KEY_RIGHT -> "→";
            case InputConstants.KEY_UP -> "↑";
            case InputConstants.KEY_DOWN -> "↓";
            default -> hotkey.keyName();
        };
    }

    public static boolean isHudOpen() {
        return QUICK_HUD.hotkey.isDown() && Platform.screen() == null;
    }

    static void listen(MusicClient client) {
        // Runs before the game itself looks at the keys that were pressed.
        GameEvents.onTickStart(() -> {
            for (Keybind keybind : values()) {
                while (keybind.hotkey.consumeClick()) {
                    if (client.isEnabled()) keybind.action.accept(client);
                }
            }
            if (client.isEnabled() && isHudOpen()) Hotkey.silenceOthers(HUD_KEYS);
        });
        // The game does not count key presses while a screen is open.
        GameEvents.onScreenKey((keyCode, scanCode) -> {
            if (keyCode == InputConstants.KEY_TAB) navigating = true;
            return client.isEnabled() && press(keyCode, scanCode, client);
        });
        GameEvents.onScreenClick((mouseX, mouseY) -> {
            navigating = false;
            return false;
        });
        GameEvents.onScreenOpening(() -> navigating = false);
    }

    private static boolean acceptsHotkeys(Screen screen) {
        if (navigating && screen.getFocused() != null) return false;
        return screen instanceof ThemedScreen themed ? !themed.isTyping() : PausePanel.isShownOn(screen);
    }

    private static boolean press(int keyCode, int scanCode, MusicClient client) {
        // A binding without a modifier also matches while one is held, so "Alt+M" has to win over "M".
        Optional<Keybind> pressed = Arrays.stream(values())
                .filter(keybind -> keybind.hotkey.isPressedBy(keyCode, scanCode))
                .min(Comparator.comparing(keybind -> !keybind.hotkey.hasModifier()));
        pressed.ifPresent(keybind -> keybind.action.accept(client));
        return pressed.isPresent();
    }

    private static void changeVolume(MusicPlayer player, float change) {
        player.setVolume(player.settings().volume() + change);
    }
}
