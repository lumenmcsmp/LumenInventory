package dev.lumenmc.inventory.shulkerpick;

import dev.lumenmc.inventory.core.ConfigFiles;
import dev.lumenmc.inventory.core.JsonFile;
import dev.lumenmc.inventory.shulkerpick.net.ShulkerPickPayload;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

/** Shulker pick: the server half of the Litematica Easy Place / Pick Block hook (the client half only exists with Litematica). */
public final class ShulkerPickModule {
    public static final JsonFile<ShulkerPickSettings> SERVER = new JsonFile<>(() -> ConfigFiles.file("shulkerpick-server.json"),
            ShulkerPickSettings.class, ShulkerPickSettings::new, ShulkerPickSettings::fix);

    private ShulkerPickModule() {}

    public static void init() {
        SERVER.load();
        PayloadTypeRegistry.serverboundPlay().register(ShulkerPickPayload.TYPE, ShulkerPickPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ShulkerPickPayload.TYPE, (payload, ctx) -> ctx.server().execute(() -> {
            try {
                ShulkerPick.handle(ctx.player(), payload.hotbarSlot(), payload.stack());
            } catch (RuntimeException e) {
                dev.lumenmc.inventory.LumenInventory.LOGGER.error("Shulker pick failed", e);
            }
        }));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> ShulkerPick.forget(handler.getPlayer().getUUID()));
    }
}
