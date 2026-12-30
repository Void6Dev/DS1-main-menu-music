package com.void2.simplemusicplayer.client.gui;

import com.void2.simplemusicplayer.client.MusicClient;
import com.void2.simplemusicplayer.client.gui.widget.ColorButton;
import com.void2.simplemusicplayer.client.gui.widget.ContextMenu;
import com.void2.simplemusicplayer.client.gui.widget.SituationList;
import com.void2.simplemusicplayer.client.gui.widget.ThemedButton;
import com.void2.simplemusicplayer.client.gui.widget.ThemedTextField;
import com.void2.simplemusicplayer.client.gui.widget.ThemedToggle;
import com.void2.simplemusicplayer.config.MusicChoice;
import com.void2.simplemusicplayer.config.MusicConfig;
import com.void2.simplemusicplayer.config.Situation;
import com.void2.simplemusicplayer.library.TrackSource;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.common.ModConfigSpec.BooleanValue;
import net.neoforged.neoforge.common.ModConfigSpec.ConfigValue;
import net.neoforged.neoforge.common.ModConfigSpec.EnumValue;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Settings, also opened from the mod list. A new switch only needs an entry in {@link #GENERAL}, {@link #LOOK} or
 * {@link #IMPORT}, a new choice one in the list of choices of its tab, and translations.
 */
public final class SettingsScreen extends ThemedScreen {
    public enum Tab { GENERAL, SITUATIONS, LOOK, IMPORT }

    private record Switch(String key, BooleanValue option) {}

    private record Choice(String key, EnumValue<?> option) {}

    private record ColorOption(String key, ConfigValue<String> option) {}

    private static final List<Switch> GENERAL = List.of(
            new Switch("enabled", MusicConfig.ENABLED),
            new Switch("resume", MusicConfig.RESUME_ON_LAUNCH),
            new Switch("game_volume", MusicConfig.RESPECT_GAME_VOLUME),
            new Switch("menu_track", MusicConfig.PLAY_MENU_TRACK),
            new Switch("level_volume", MusicConfig.LEVEL_VOLUME),
            new Switch("jukebox", MusicConfig.PAUSE_FOR_JUKEBOX));
    private static final List<Choice> GENERAL_CHOICES = List.of(new Choice("crossfade", MusicConfig.CROSSFADE));
    private static final List<Switch> LOOK = List.of(
            new Switch("menu_buttons", MusicConfig.SHOW_MENU_BUTTONS),
            new Switch("track_toast", MusicConfig.SHOW_TRACK_TOAST));
    private static final Choice POSITION = new Choice("position", MusicConfig.TOAST_POSITION);
    private static final List<Choice> IMPORT_CHOICES = List.of(
            new Choice("quality", MusicConfig.IMPORT_QUALITY),
            new Choice("covers", MusicConfig.IMPORT_COVERS),
            new Choice("max_length", MusicConfig.IMPORT_MAX_LENGTH));
    private static final List<Switch> IMPORT = List.of(
            new Switch("ask_tracks", MusicConfig.IMPORT_ASK),
            new Switch("make_playlist", MusicConfig.IMPORT_PLAYLIST),
            new Switch("playlist_icon", MusicConfig.IMPORT_PLAYLIST_ICON),
            new Switch("artist", MusicConfig.IMPORT_ARTIST),
            new Switch("normalize", MusicConfig.IMPORT_NORMALIZE),
            new Switch("play", MusicConfig.IMPORT_PLAY));
    private static final List<ColorOption> COLORS = List.of(
            new ColorOption("accent_color", MusicConfig.ACCENT_COLOR),
            new ColorOption("panel_color", MusicConfig.PANEL_COLOR),
            new ColorOption("text_color", MusicConfig.TEXT_COLOR));

    private static final int ROW = Theme.CONTROL_HEIGHT + 2;
    private static final int CODE_WIDTH = 50;
    private static final int HINT_LINE = 10;

    /** Null if the mod could not start. */
    private final MusicClient client;
    private Tab tab;
    private SituationList situations;
    private List<FormattedCharSequence> hint = List.of();
    private int hintY;
    private int choicesY;
    private int colorsY;

    public SettingsScreen(Screen parent, MusicClient client) {
        this(parent, client, Tab.GENERAL);
    }

    public SettingsScreen(Screen parent, MusicClient client, Tab tab) {
        super(Theme.translate("settings"), parent, 300, 160);
        this.client = client;
        this.tab = tab;
    }

    @Override
    protected int wantedHeight(int contentWidth) {
        int frame = Theme.HEADER_HEIGHT + 2 * Theme.PADDING;
        return switch (tab) {
            case GENERAL -> frame + (GENERAL.size() + GENERAL_CHOICES.size()) * ROW + Theme.GAP + Theme.CONTROL_HEIGHT;
            case SITUATIONS -> 208;
            case LOOK -> super.wantedHeight(contentWidth);
            case IMPORT -> frame + (IMPORT_CHOICES.size() + IMPORT.size()) * ROW;
        };
    }

    @Override
    protected void buildContent() {
        addTab(Theme.translate("settings.general"), () -> tab == Tab.GENERAL, () -> tab = Tab.GENERAL);
        addTab(Theme.translate("settings.situations"), () -> tab == Tab.SITUATIONS, () -> tab = Tab.SITUATIONS);
        addTab(Theme.translate("settings.look"), () -> tab == Tab.LOOK, () -> tab = Tab.LOOK);
        addTab(Theme.translate("settings.import"), () -> tab == Tab.IMPORT, () -> tab = Tab.IMPORT);
        switch (tab) {
            case GENERAL -> buildGeneral();
            case SITUATIONS -> buildSituations();
            case LOOK -> buildLook();
            case IMPORT -> buildSwitches(IMPORT, buildChoices(IMPORT_CHOICES, top));
        }
    }

    /** Returns where the next row belongs. */
    private int buildSwitches(List<Switch> switches, int y) {
        for (Switch entry : switches) {
            addRenderableWidget(new ThemedToggle(left, y, contentWidth(),
                    Theme.translate("settings." + entry.key), Theme.translate("settings." + entry.key + ".tooltip"),
                    entry.option::get, value -> MusicConfig.set(entry.option, value)));
            y += ROW;
        }
        return y;
    }

    private int buildChoices(List<Choice> choices, int y) {
        choicesY = y;
        int buttonWidth = contentWidth() / 2 - Theme.GAP;
        for (Choice choice : choices) {
            String values = "settings." + choice.key + ".";
            addRenderableWidget(ThemedButton.text(() -> Theme.translate(values + choice.option.get().name().toLowerCase(Locale.ROOT)),
                            buttonWidth, () -> chooseNext(choice.option))
                    .withHint(Theme.translate("settings." + choice.key + ".tooltip")).at(right - Theme.GAP - buttonWidth, y));
            y += ROW;
        }
        return y;
    }

    private static <T extends Enum<T>> void chooseNext(EnumValue<T> option) {
        T[] values = option.get().getDeclaringClass().getEnumConstants();
        MusicConfig.set(option, values[(option.get().ordinal() + 1) % values.length]);
    }

    // ---- general ----

    private void buildGeneral() {
        buildChoices(GENERAL_CHOICES, buildSwitches(GENERAL, top));
        int buttonWidth = (contentWidth() - Theme.GAP) / 2;
        int buttonY = bottom - Theme.CONTROL_HEIGHT;
        addRenderableWidget(ThemedButton.text(Theme.translate("open_folder"), buttonWidth,
                () -> Util.getPlatform().openPath(client.library().paths().root())).at(left, buttonY));
        addRenderableWidget(ThemedButton.text(Theme.translate("settings.open_file"), buttonWidth,
                () -> Util.getPlatform().openPath(MusicConfig.file())).at(right - buttonWidth, buttonY));
    }

    // ---- situations ----

    private void buildSituations() {
        hint = font.split(Theme.translate("settings.situations.hint"), contentWidth());
        hintY = bottom - hint.size() * HINT_LINE + 2;
        double scroll = situations == null ? 0 : situations.scroll();
        situations = addRenderableWidget(new SituationList(left, top, contentWidth(), hintY - Theme.PADDING - top, client, this::openChoices));
        situations.scrollTo(scroll);
    }

    private void openChoices(Situation situation, int x, int y) {
        List<MusicChoice> choices = new ArrayList<>(List.of(MusicChoice.NOTHING,
                MusicChoice.of(TrackSource.ALL), MusicChoice.of(TrackSource.FAVORITES), MusicChoice.of(TrackSource.GAME_MUSIC)));
        client.playlists().all().forEach(playlist -> choices.add(MusicChoice.of(TrackSource.of(playlist))));
        openMenu(x, y, choices.stream()
                .map(choice -> new ContextMenu.Item(client.nameOf(choice), () -> MusicConfig.setMusic(situation, choice))).toList());
    }

    // ---- look ----

    private void buildLook() {
        colorsY = buildChoices(List.of(POSITION), buildSwitches(LOOK, top));
        for (int i = 0; i < COLORS.size(); i++) buildColor(COLORS.get(i), colorsY + i * ROW);

        addRenderableWidget(ThemedButton.text(Theme.translate("settings.reset_colors"), contentWidth(), () -> {
            for (ColorOption color : COLORS) MusicConfig.set(color.option, color.option.getDefault());
            rebuildWidgets();
        }).at(left, bottom - Theme.CONTROL_HEIGHT));
    }

    private void buildColor(ColorOption color, int y) {
        int pickX = right - Theme.GAP - Theme.CONTROL_HEIGHT;
        ThemedTextField code = new ThemedTextField(pickX - Theme.GAP - CODE_WIDTH, y, CODE_WIDTH, Component.literal("RRGGBB"), 7, () -> setFocused(null));
        code.setValue(color.option.get());
        code.setResponder(text -> {
            if (MusicConfig.isColor(text)) MusicConfig.set(color.option, text.strip());
        });
        addRenderableWidget(code);
        addRenderableWidget(new ColorButton(pickX, y, () -> MusicConfig.parseColor(color.option.get()),
                () -> minecraft.setScreen(new ColorPickerScreen(this, Theme.translate("settings." + color.key),
                        MusicConfig.parseColor(color.option.get()), picked -> {
                            MusicConfig.set(color.option, MusicConfig.formatColor(picked));
                            rebuildWidgets();
                        }))));
    }

    // ---- drawing ----

    @Override
    protected void renderContent(GuiGraphics graphics, int mouseX, int mouseY) {
        switch (tab) {
            case GENERAL -> labelChoices(graphics, GENERAL_CHOICES);
            case SITUATIONS -> {
                for (int i = 0; i < hint.size(); i++) {
                    graphics.drawString(font, hint.get(i), left, hintY + i * HINT_LINE, Theme.textMuted(), false);
                }
            }
            case LOOK -> {
                labelChoices(graphics, List.of(POSITION));
                labelColors(graphics);
            }
            case IMPORT -> labelChoices(graphics, IMPORT_CHOICES);
        }
    }

    private void labelChoices(GuiGraphics graphics, List<Choice> choices) {
        for (int i = 0; i < choices.size(); i++) {
            label(graphics, Theme.translate("settings." + choices.get(i).key), left + Theme.GAP, choicesY + i * ROW,
                    contentWidth() / 2 - Theme.GAP, Theme.text());
        }
    }

    private void labelColors(GuiGraphics graphics) {
        int colorWidth = contentWidth() - Theme.CONTROL_HEIGHT - CODE_WIDTH - 4 * Theme.GAP;
        for (int i = 0; i < COLORS.size(); i++) {
            label(graphics, Theme.translate("settings." + COLORS.get(i).key), left + Theme.GAP, colorsY + i * ROW, colorWidth, Theme.text());
        }
    }

    private static void label(GuiGraphics graphics, Component text, int x, int y, int maxWidth, int color) {
        Theme.text(graphics, text, x, Theme.centerText(y, Theme.CONTROL_HEIGHT), maxWidth, color);
    }

    @Override
    public void removed() {
        MusicConfig.flush();
    }
}
