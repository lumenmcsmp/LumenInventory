package dev.lumenmc.inventory.craft.client;

import dev.lumenmc.inventory.craft.CraftSettings;
import dev.lumenmc.ui.config.ConfigBuilder;
import java.util.ArrayList;
import java.util.Arrays;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Where crafting takes from. Built with LumenUI. */
public final class OptionsScreen {
    private OptionsScreen() {}

    private static Component t(String key) {
        return Component.translatable("lumeninventory.craft." + key);
    }

    public static Screen create(Screen parent) {
        CraftSettings c = CraftClient.CONFIG.get();
        return ConfigBuilder.create(t("title"))
                .onSave(CraftClient::save)
                .toggle(t("enabled"), () -> c.enabled, v -> c.enabled = v, true).tooltip(t("enabled_tip"))
                .toggle(t("inventory_shulkers"), () -> c.inventoryShulkers, v -> c.inventoryShulkers = v, true)
                .toggle(t("backpack"), () -> c.backpack, v -> c.backpack = v, true)
                .toggle(t("backpack_shulkers"), () -> c.backpackShulkers, v -> c.backpackShulkers = v, true)
                .toggle(t("containers"), () -> c.containers, v -> c.containers = v, false).tooltip(t("containers_tip"))
                .text(t("excluded"), () -> String.join(", ", c.excludedItems), v -> c.excludedItems = new ArrayList<>(Arrays.asList(v.split("[,\\s]+"))), "", 2000)
                .tooltip(t("excluded_tip"))
                .build(parent);
    }
}
