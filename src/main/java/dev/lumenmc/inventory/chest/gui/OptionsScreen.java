package dev.lumenmc.inventory.chest.gui;

import dev.lumenmc.inventory.chest.data.ClientConfig;
import dev.lumenmc.inventory.chest.data.Lang;
import dev.lumenmc.ui.config.ConfigBuilder;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Options screen, opened from Mod Menu or from the panel: language and result pop-up. Built with LumenUI. */
public final class OptionsScreen {
    private OptionsScreen() {
    }

    public static Screen create(Screen parent) {
        ClientConfig c = ClientConfig.get();
        return ConfigBuilder.create(Lang.t("options.title"))
                .onSave(ClientConfig::save)
                .dropdown(Lang.t("options.language"), List.of(ClientConfig.Language.values()), () -> c.language,
                        v -> c.language = v, ClientConfig.Language.AUTO, OptionsScreen::languageName)
                .tooltip(Lang.t("options.language_tip"))
                .toggle(Lang.t("options.toast"), () -> c.showToast, v -> c.showToast = v, true)
                .tooltip(Lang.t("options.toast_tip"))
                .build(parent);
    }

    private static Component languageName(ClientConfig.Language l) {
        return switch (l) {
            case AUTO -> Lang.t("options.language_auto");
            case ENGLISH -> Component.literal("English");
            case SPANISH -> Component.literal("Español");
        };
    }
}
