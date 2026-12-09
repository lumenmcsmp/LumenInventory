package dev.lumenmc.inventory.tidyup.client.gui;

import net.minecraft.client.resources.language.I18n;
import dev.lumenmc.inventory.tidyup.logic.Op;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * The only door from the rest of the mod into LumenUI. Every method works without it (plain vanilla fallback),
 * so a server or client without lumenui never loads the classes that import it.
 */
public final class UiBridge {
    private UiBridge() {}

    public static boolean ui() { return FabricLoader.getInstance().isModLoaded("lumenui"); }

    public static void openOptions(Screen parent) {
        Minecraft mc = Minecraft.getInstance();
        if (!ui()) {
            notify(mc, Component.translatable("lumentidyup.needs_ui"), true);
            return;
        }
        mc.setScreenAndShow(OptionsScreen.create(parent));
    }

    public static void openPolicy(Screen parent, String menuClass, Component title) {
        Minecraft mc = Minecraft.getInstance();
        if (!ui()) {
            notify(mc, Component.translatable("lumentidyup.needs_ui"), true);
            return;
        }
        mc.setScreenAndShow(PolicyScreen.create(parent, menuClass, title));
    }

    public static Tooltip tooltip(String key, Op op) {
        if (ui()) return UiCalls.tooltip(key, op);
        return Tooltip.create(Component.translatable(key));
    }

    /**
     * Adds a button to a vanilla screen. With LumenUI the player can hide or drag it (Mod Menu, LumenUI,
     * I18n.get("lumentidyup.ui.screen_buttons")); without it the button just sits at its default spot, asked every frame.
     */
    public static void addButton(Screen screen, String id, String nameKey, net.minecraft.client.gui.components.AbstractWidget button,
                                 java.util.function.Supplier<int[]> defaultPos) {
        dev.lumenmc.inventory.client.UiButtons.add(screen, id, nameKey, button, defaultPos);
    }

    /** Toast with LumenUI, otherwise the action-bar line. */
    public static void notify(Minecraft mc, Component message, boolean bad) {
        if (ui()) {
            UiCalls.toast(message, bad);
        } else if (mc.player != null) {
            mc.player.sendOverlayMessage(message);
        }
    }
}
