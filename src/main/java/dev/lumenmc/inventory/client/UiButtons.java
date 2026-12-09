package dev.lumenmc.inventory.client;

import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Adds a button to a vanilla screen. With LumenUI the player can hide or drag it (Mod Menu, LumenUI, "Screen buttons");
 * without it the button just sits at its default spot, asked every frame. Only {@link Lib} touches LumenUI classes.
 *
 * <p>The ids keep the prefixes of the mods this one replaces, so saved button positions and hidden buttons still apply.
 */
public final class UiButtons {
    private UiButtons() {}

    public static void add(Screen screen, String id, String nameKey, AbstractWidget button, Supplier<int[]> defaultPos) {
        if (FabricLoader.getInstance().isModLoaded("lumenui")) {
            Lib.add(screen, id, nameKey, button, defaultPos);
            return;
        }
        Screens.getWidgets(screen).add(button);
        Runnable place = () -> {
            int[] p = defaultPos.get();
            button.setX(p[0]);
            button.setY(p[1]);
        };
        place.run();
        ScreenEvents.beforeExtract(screen).register((s, g, mx, my, dt) -> place.run());
    }

    /** Joins LumenUI's self-stacking column (0.4.0+); otherwise the button sits at {@code defaultPos}. */
    public static void addStacked(Screen screen, String id, String nameKey, AbstractWidget button, Supplier<int[]> columnTop,
                                  Supplier<int[]> defaultPos, int priority) {
        if (FabricLoader.getInstance().isModLoaded("lumenui")) {
            try {
                Lib.stacked(screen, id, nameKey, button, columnTop, defaultPos, priority);
                return;
            } catch (NoSuchMethodError olderLumenUi) {
                // thrown before anything was added: fall back to the fixed spot
            }
        }
        add(screen, id, nameKey, button, defaultPos);
    }

    /** Saves "hidden" for a button id, unless the player already has a saved choice. No-op without LumenUI. */
    public static void hideUnlessChosen(String id) {
        if (FabricLoader.getInstance().isModLoaded("lumenui")) Lib.hide(id);
    }

    private static final class Lib {
        static void add(Screen screen, String id, String nameKey, AbstractWidget button, Supplier<int[]> defaultPos) {
            dev.lumenmc.ui.overlay.ScreenButtons.add(screen, id, Component.translatable(nameKey), button, defaultPos);
        }

        static void stacked(Screen screen, String id, String nameKey, AbstractWidget button, Supplier<int[]> columnTop,
                            Supplier<int[]> defaultPos, int priority) {
            dev.lumenmc.ui.overlay.ScreenButtons.addStacked(screen, id, Component.translatable(nameKey), button, columnTop,
                    defaultPos, priority);
        }

        static void hide(String id) {
            var prefs = dev.lumenmc.ui.overlay.ButtonStore.prefs();
            if (prefs.savedIds().contains(id)) return;
            prefs.setEnabled(id, false);
            dev.lumenmc.ui.overlay.ButtonStore.save();
        }
    }
}
