package dev.lumenmc.inventory.autoshulker.client.gui;

import dev.lumenmc.inventory.autoshulker.client.ClientConfig;
import dev.lumenmc.ui.config.ConfigBuilder;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Client options, opened from Mod Menu. Built with LumenUI. */
public final class OptionsScreen {
    private OptionsScreen() {}

    public static Screen create(Screen parent) {
        ClientConfig c = ClientConfig.get();
        return ConfigBuilder.create(Component.translatable("lumenautoshulker.options.title"))
                .onSave(ClientConfig::save)
                .toggle(Component.translatable("lumenautoshulker.options.pickup"), () -> c.autoPickup, v -> c.autoPickup = v, true)
                .tooltip(Component.translatable("lumenautoshulker.options.pickup_tip"))
                .choice(Component.translatable("lumenautoshulker.options.when"), List.of(false, true), () -> c.alwaysStore, v -> c.alwaysStore = v, false,
                        v -> Component.translatable(v ? "lumenautoshulker.options.when_always" : "lumenautoshulker.options.when_full"))
                .tooltip(Component.translatable("lumenautoshulker.options.when_tip"))
                .choice(Component.translatable("lumenautoshulker.options.filter_mode"), List.of(0, 1, 2), () -> c.filterMode, v -> c.filterMode = v, 0,
                        v -> Component.translatable("lumenautoshulker.options.filter_mode." + v))
                .tooltip(Component.translatable("lumenautoshulker.options.filter_mode_tip"))
                .action(Component.translatable("lumenautoshulker.options.filter_edit"), () -> {
                    ClientConfig.save();
                    Minecraft mc = Minecraft.getInstance();
                    mc.setScreenAndShow(FilterScreen.create(mc.gui.screen()));
                })
                .toggle(Component.translatable("lumenautoshulker.options.shift"), () -> c.shiftClick, v -> c.shiftClick = v, true)
                .tooltip(Component.translatable("lumenautoshulker.options.shift_tip"))
                .toggle(Component.translatable("lumenautoshulker.options.skip_locked"), () -> c.skipLockedBoxes, v -> c.skipLockedBoxes = v, true)
                .tooltip(Component.translatable("lumenautoshulker.options.skip_locked_tip"))
                .toggle(Component.translatable("lumenautoshulker.options.actionbar"), () -> c.actionBar, v -> c.actionBar = v, true)
                .toggle(Component.translatable("lumenautoshulker.options.sound"), () -> c.sound, v -> c.sound = v, false)
                .build(parent);
    }
}
