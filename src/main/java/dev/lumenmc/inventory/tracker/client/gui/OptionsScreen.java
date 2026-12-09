package dev.lumenmc.inventory.tracker.client.gui;

import dev.lumenmc.inventory.tracker.client.ClientConfig;
import dev.lumenmc.inventory.tracker.client.Tracker;
import dev.lumenmc.ui.config.ConfigBuilder;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Options, built with LumenUI. The search key itself is in Controls. */
public final class OptionsScreen {
    private OptionsScreen() {}

    public static Screen create(Screen parent) {
        ClientConfig c = ClientConfig.get();
        return ConfigBuilder.create(Component.translatable("lumenchesttracker.options.title"))
                .onSave(() -> {
                    ClientConfig.save();
                    Tracker.panelChanged();
                })
                .section(Component.translatable("lumenchesttracker.options.general").getString())
                .toggle(Component.translatable("lumenchesttracker.options.enabled"), () -> c.enabled, v -> c.enabled = v, true)
                .tooltip(Component.translatable("lumenchesttracker.options.enabled_tip"))
                .toggle(Component.translatable("lumenchesttracker.options.button"), () -> c.showButton, v -> c.showButton = v, true)
                .tooltip(Component.translatable("lumenchesttracker.options.button_tip"))
                .integer(Component.translatable("lumenchesttracker.options.highlight"), () -> c.highlightSeconds, v -> c.highlightSeconds = v, ClientConfig.DEFAULT_HIGHLIGHT, 10, 900)
                .tooltip(Component.translatable("lumenchesttracker.options.highlight_tip"))
                .toggle(Component.translatable("lumenchesttracker.options.forget"), () -> c.forgetBroken, v -> c.forgetBroken = v, true)
                .tooltip(Component.translatable("lumenchesttracker.options.forget_tip"))
                .section(Component.translatable("lumenchesttracker.options.panel").getString())
                .toggle(Component.translatable("lumenchesttracker.options.panel_on"), () -> c.panelEnabled, v -> c.panelEnabled = v, false)
                .tooltip(Component.translatable("lumenchesttracker.options.panel_on_tip"))
                .text(Component.translatable("lumenchesttracker.options.panel_url"), () -> c.panelUrl, v -> c.panelUrl = v.strip(), "", 200)
                .text(Component.translatable("lumenchesttracker.options.panel_token"), () -> c.panelToken, v -> c.panelToken = v.strip(), "", 200)
                .tooltip(Component.translatable("lumenchesttracker.options.panel_token_tip"))
                .build(parent);
    }
}
