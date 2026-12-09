package dev.lumenmc.inventory.restock.client;

import dev.lumenmc.inventory.core.ConfigFiles;
import dev.lumenmc.inventory.core.JsonFile;
import dev.lumenmc.inventory.restock.RestockSettings;
import dev.lumenmc.inventory.restock.net.RestockPrefsPayload;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** Sends the player's AutoRestock choices to the server, which does all the work. */
public final class RestockClient {
    public static final JsonFile<RestockSettings> CONFIG = new JsonFile<>(() -> ConfigFiles.file("restock-client.json"),
            RestockSettings.class, RestockSettings::new, RestockSettings::fix);
    private static boolean dirty = true;

    private RestockClient() {}

    public static void init() {
        CONFIG.load();
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> dirty = true);
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (!dirty || mc.player == null || !ClientPlayNetworking.canSend(RestockPrefsPayload.TYPE)) return;
            ClientPlayNetworking.send(new RestockPrefsPayload(CONFIG.get().copy().fix()));
            dirty = false;
        });
    }

    public static void save() {
        CONFIG.get().fix();
        CONFIG.save();
        dirty = true;
    }
}
