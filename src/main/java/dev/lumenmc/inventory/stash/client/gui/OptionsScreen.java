package dev.lumenmc.inventory.stash.client.gui;

import dev.lumenmc.inventory.stash.client.ClientConfig;
import dev.lumenmc.ui.config.ConfigBuilder;
import dev.lumenmc.ui.dialog.ChoiceDialog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Client options, opened from Mod Menu or from the panel. Built with LumenUI. */
public final class OptionsScreen {
    private OptionsScreen() {
    }

    public static Screen create(Screen parent) {
        ClientConfig c = ClientConfig.get();
        Component help = Component.empty()
                .append(Component.translatable("lumenstashrange.options.help_keys")).append("\n\n")
                .append(Component.translatable("lumenstashrange.options.help_lock")).append("\n\n")
                .append(Component.translatable("lumenstashrange.options.help_server"));
        return ConfigBuilder.create(Component.translatable("lumenstashrange.options.title"))
                .onSave(() -> {
                    c.prefsChosen = true;
                    ClientConfig.save();
                    dev.lumenmc.inventory.stash.client.StashClient.sendPrefs();
                })
                .toggle(Component.translatable("lumenstashrange.options.backpack"), () -> c.stackBackpack, v -> c.stackBackpack = v, true)
                .tooltip(Component.translatable("lumenstashrange.options.backpack_tip"))
                .toggle(Component.translatable("lumenstashrange.options.inventory_shulkers"), () -> c.stackInventoryShulkers,
                        v -> c.stackInventoryShulkers = v, false)
                .tooltip(Component.translatable("lumenstashrange.options.inventory_shulkers_tip"))
                .toggle(Component.translatable("lumenstashrange.options.panel_button"), () -> c.showPanelButton, v -> c.showPanelButton = v, true)
                .tooltip(Component.translatable("lumenstashrange.options.panel_button_tip"))
                .toggle(Component.translatable("lumenstashrange.options.animation"), () -> c.animation, v -> c.animation = v, true)
                .tooltip(Component.translatable("lumenstashrange.options.animation_tip"))
                .toggle(Component.translatable("lumenstashrange.options.sound"), () -> c.sound, v -> c.sound = v, true)
                .tooltip(Component.translatable("lumenstashrange.options.sound_tip"))
                .action(Component.translatable("lumenstashrange.options.clear_locks", c.lockCount()), () -> {
                    c.clearLocks();
                    ClientConfig.save();
                    Minecraft.getInstance().setScreenAndShow(create(parent));
                })
                .tooltip(Component.translatable("lumenstashrange.options.clear_tip"))
                .action(Component.translatable("lumenstashrange.options.help_title"), () -> Minecraft.getInstance()
                        .setScreenAndShow(new ChoiceDialog<Void>(create(parent), Component.translatable("lumenstashrange.options.help_title"),
                                help, List.of(), v -> { })))
                .build(parent);
    }
}
