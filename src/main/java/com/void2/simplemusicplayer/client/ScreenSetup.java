package com.void2.simplemusicplayer.client;

import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;

import java.util.List;
import java.util.function.Consumer;

/**
 * A screen of the game that has just placed its widgets.
 *
 * @param target adds one more widget to the screen
 */
public record ScreenSetup(Screen screen, List<? extends GuiEventListener> widgets, Consumer<AbstractWidget> target) {}
