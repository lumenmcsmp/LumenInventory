package dev.lumenmc.inventory.restock.client;

import dev.lumenmc.inventory.restock.RestockSettings;
import dev.lumenmc.ui.config.ConfigBuilder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** AutoRestock options. Built with LumenUI. */
public final class OptionsScreen {
    private OptionsScreen() {}

    private static Component t(String key) {
        return Component.translatable("lumeninventory.restock." + key);
    }

    public static Screen create(Screen parent) {
        RestockSettings c = RestockClient.CONFIG.get();
        return ConfigBuilder.create(t("title"))
                .onSave(RestockClient::save)
                .toggle(t("enabled"), () -> c.enabled, v -> c.enabled = v, true).tooltip(t("enabled_tip"))
                .toggle(t("offhand"), () -> c.offhand, v -> c.offhand = v, false)
                .integer(t("threshold"), () -> c.threshold, v -> c.threshold = v, 0, 0, RestockSettings.MAX_THRESHOLD).tooltip(t("threshold_tip"))
                .section(t("what").getString())
                .toggle(t("tools"), () -> c.tools, v -> c.tools = v, true).tooltip(t("tools_tip"))
                .toggle(t("food"), () -> c.food, v -> c.food = v, true)
                .toggle(t("blocks"), () -> c.blocks, v -> c.blocks = v, true)
                .toggle(t("potions"), () -> c.potions, v -> c.potions = v, true)
                .toggle(t("other"), () -> c.other, v -> c.other = v, true)
                .section(t("where").getString())
                .text(t("sources"), () -> String.join(", ", c.sources), v -> c.sources = split(v),
                        String.join(", ", RestockSettings.ALL_SOURCES), 120).tooltip(t("sources_tip"))
                .text(t("excluded"), () -> String.join(", ", c.excludedItems), v -> c.excludedItems = split(v), "", 2000).tooltip(t("excluded_tip"))
                .build(parent);
    }

    private static List<String> split(String text) {
        return new ArrayList<>(Arrays.asList(text.split("[,\\s]+")));
    }
}
