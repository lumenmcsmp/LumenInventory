package dev.lumenmc.inventory.tracker.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** Only called when LumenUI is installed, so the screen classes are never linked without it. */
final class LibGate {
    private LibGate() {}

    static void openSearch(Minecraft mc, Screen parent) {
        mc.setScreenAndShow(dev.lumenmc.inventory.tracker.client.gui.SearchScreen.create(parent));
    }
}
