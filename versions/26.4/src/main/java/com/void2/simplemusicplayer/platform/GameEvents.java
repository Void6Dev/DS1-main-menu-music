package com.void2.simplemusicplayer.platform;

import com.void2.simplemusicplayer.client.ScreenSetup;
import com.void2.simplemusicplayer.client.gui.Theme;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderHudEvent;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.SelectMusicEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.GameShuttingDownEvent;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** What the mod wants to know from the game. Everything is called on the main thread. */
public final class GameEvents {
    private static final IEventBus BUS = NeoForge.EVENT_BUS;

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
        BUS.addListener(RenderTooltipEvent.Pre.class, event -> {
            if (!Theme.stylesTooltips()) return;
            event.setCanceled(true);
            drawTooltip(event);
        });
    }

    private GameEvents() {}

    /** The game draws tooltips with textures, which cannot take the colors of the user. */
    private static void drawTooltip(RenderTooltipEvent.Pre event) {
        int width = 0;
        int height = 0;
        for (ClientTooltipComponent line : event.getComponents()) {
            width = Math.max(width, line.getWidth(event.getFont()));
            height += line.getHeight(event.getFont());
        }
        // The last line has no distance to a next one.
        height -= 2;
        var position = event.getTooltipPositioner().positionTooltip(event.getScreenWidth(), event.getScreenHeight(),
                event.getX(), event.getY(), width, height);
        int y = position.y();
        Theme.box(new Canvas(event.getGraphics()), position.x() - 4, y - 4, width + 8, height + 8, Theme.control(), Theme.controlBorder());
        for (ClientTooltipComponent line : event.getComponents()) {
            line.extractText(event.getGraphics(), event.getFont(), position.x(), y);
            y += line.getHeight(event.getFont());
        }
    }

    /** Before the game looks at the keys that were pressed. */
    public static void onTickStart(Runnable listener) {
        BUS.addListener(ClientTickEvent.Pre.class, event -> listener.run());
    }

    public static void onTickEnd(Runnable listener) {
        BUS.addListener(ClientTickEvent.Post.class, event -> listener.run());
    }

    public static void onShutdown(Runnable listener) {
        BUS.addListener(GameShuttingDownEvent.class, event -> listener.run());
    }

    /** Stops the music of the game and lets it start again as soon as the condition is false. */
    public static void silenceGameMusicWhile(BooleanSupplier condition) {
        BUS.addListener(SelectMusicEvent.class, event -> {
            if (condition.getAsBoolean()) event.overrideMusic(null);
        });
    }

    public static void onScreenOpening(Runnable listener) {
        BUS.addListener(ScreenEvent.Opening.class, event -> listener.run());
    }

    public static void onScreenInit(Consumer<ScreenSetup> listener) {
        BUS.addListener(ScreenEvent.Init.Post.class, event ->
                listener.accept(new ScreenSetup(event.getScreen(), event.getListenersList(), event::addListener)));
    }

    public static void onScreenKey(KeyListener listener) {
        BUS.addListener(ScreenEvent.KeyPressed.Pre.class, event -> {
            if (listener.onKey(event.getKey(), event.getKeycode())) event.setCanceled(true);
        });
    }

    public static void onScreenClick(ClickListener listener) {
        BUS.addListener(ScreenEvent.MouseButtonPressed.Pre.class, event -> {
            if (listener.onClick(event.getMouseX(), event.getMouseY())) event.setCanceled(true);
        });
    }

    /** Draws over an open screen. */
    public static void onScreenDrawn(ScreenPainter painter) {
        BUS.addListener(ScreenEvent.Render.Post.class, event ->
                painter.draw(new Canvas(event.getGuiGraphics()), event.getGuiGraphics().mouseX(), event.getGuiGraphics().mouseY()));
    }

    /** Draws over the hud, also while a screen is open. */
    public static void onHudDrawn(Consumer<Canvas> painter) {
        BUS.addListener(RenderHudEvent.Post.class, event -> painter.accept(new Canvas(event.getGuiGraphics())));
    }
}
