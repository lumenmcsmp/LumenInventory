package dev.lumenmc.inventory.stash.client;

import dev.lumenmc.inventory.stash.client.gui.StashPanelScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * Only called when LumenUI is installed. Constructing the screen straight from {@link StashClient} made the
 * JVM verifier load StashPanelScreen (a LumenUI subclass) while linking that class, which crashed without the library.
 */
final class LibGate {
    private LibGate() {
    }

    static void openPanel(Minecraft client, Screen from) {
        client.setScreenAndShow(new StashPanelScreen(from));
    }

    static void openAssign(Minecraft client, dev.lumenmc.inventory.stash.net.AssignState state) {
        client.setScreenAndShow(dev.lumenmc.inventory.stash.client.gui.AssignScreen.create(state));
    }

    static void assignState(Minecraft client, dev.lumenmc.inventory.stash.net.AssignState state) {
        dev.lumenmc.inventory.stash.client.gui.AssignScreen.update(client, state);
    }
}
