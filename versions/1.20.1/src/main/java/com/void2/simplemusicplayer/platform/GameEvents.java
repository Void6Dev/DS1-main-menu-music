package com.void2.simplemusicplayer.platform;

import com.void2.simplemusicplayer.client.ScreenSetup;
import com.void2.simplemusicplayer.client.gui.Theme;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.GameShuttingDownEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** What the mod wants to know from the game. Everything is called on the main thread. */
public final class GameEvents {
    private static BooleanSupplier musicSilenced = () -> false;

    /** Returns true if the game must not use the key as well. */
    @FunctionalInterface
    public interface KeyListener {
        boolean onKey(int keyCode, int scanCode);
    }

    /** Returns true if the screen must not get the click. */
    @FunctionalInterface
    public interface ClickListener {
        boolean onClick(double mouseX, double mouseY);
    }

    @FunctionalInterface
    public interface ScreenPainter {
        void draw(Canvas canvas, int mouseX, int mouseY);
    }

    static {
        on(RenderTooltipEvent.Color.class, event -> {
            if (!Theme.stylesTooltips()) return;
            event.setBackground(Theme.control());
            event.setBorderStart(Theme.controlBorder());
            event.setBorderEnd(Theme.controlBorder());
        });
        on(ScreenEvent.Init.Post.class, event -> {
            if (event.getScreen() instanceof TitleScreen title) Panorama.continueFrom(title);
        });
        on(ScreenEvent.MouseButtonReleased.Pre.class, event ->
                releasePressed(event.getScreen(), event.getMouseX(), event.getMouseY(), event.getButton()));
    }

    private GameEvents() {}

    private static <T extends Event> void on(Class<T> type, Consumer<T> listener) {
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, type, listener);
    }

    /** The screens of the game only tell the widget below the mouse, so ours would miss it when the mouse has left them. */
    private static void releasePressed(Screen screen, double mouseX, double mouseY, int button) {
        if (screen instanceof BaseScreen || !screen.isDragging() || !(screen.getFocused() instanceof BaseWidget pressed)) return;
        if (screen.getChildAt(mouseX, mouseY).orElse(null) != pressed) pressed.mouseReleased(mouseX, mouseY, button);
    }

    /** Before the game looks at the keys that were pressed. */
    public static void onTickStart(Runnable listener) {
        on(TickEvent.ClientTickEvent.class, event -> {
            if (event.phase == TickEvent.Phase.START) listener.run();
        });
    }

    public static void onTickEnd(Runnable listener) {
        on(TickEvent.ClientTickEvent.class, event -> {
            if (event.phase == TickEvent.Phase.END) listener.run();
        });
    }

    public static void onShutdown(Runnable listener) {
        on(GameShuttingDownEvent.class, event -> listener.run());
    }

    /** Stops the music of the game and lets it start again as soon as the condition is false. */
    public static void silenceGameMusicWhile(BooleanSupplier condition) {
        musicSilenced = condition;
    }

    /** Asked in every tick. */
    public static boolean isGameMusicSilenced() {
        return musicSilenced.getAsBoolean();
    }

    public static void onScreenOpening(Runnable listener) {
        on(ScreenEvent.Opening.class, event -> listener.run());
    }

    public static void onScreenInit(Consumer<ScreenSetup> listener) {
        on(ScreenEvent.Init.Post.class, event ->
                listener.accept(new ScreenSetup(event.getScreen(), event.getListenersList(), event::addListener)));
    }

    public static void onScreenKey(KeyListener listener) {
        on(ScreenEvent.KeyPressed.Pre.class, event -> {
            if (listener.onKey(event.getKeyCode(), event.getScanCode())) event.setCanceled(true);
        });
    }

    public static void onScreenClick(ClickListener listener) {
        on(ScreenEvent.MouseButtonPressed.Pre.class, event -> {
            if (listener.onClick(event.getMouseX(), event.getMouseY())) event.setCanceled(true);
        });
    }

    /** Draws over an open screen. */
    public static void onScreenDrawn(ScreenPainter painter) {
        on(ScreenEvent.Render.Post.class, event ->
                painter.draw(new Canvas(event.getGuiGraphics()), event.getMouseX(), event.getMouseY()));
    }

    /** Draws over the hud, also while a screen is open. */
    public static void onHudDrawn(Consumer<Canvas> painter) {
        on(RenderGuiEvent.Post.class, event -> painter.accept(new Canvas(event.getGuiGraphics())));
    }
}
