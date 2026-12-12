package dev.lumenmc.inventory.autoshulker;

import dev.lumenmc.inventory.autoshulker.command.LumenAutoShulkerCommands;
import dev.lumenmc.inventory.autoshulker.net.PrefsPayload;
import dev.lumenmc.inventory.autoshulker.net.StoredNotice;
import dev.lumenmc.inventory.autoshulker.server.Notices;
import dev.lumenmc.inventory.autoshulker.server.PlayerPrefs;
import dev.lumenmc.inventory.autoshulker.server.ServerConfig;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

/** Overflow into shulker boxes. */
public final class AutoShulkerModule {
    public static final String ID = "lumenautoshulker";
    public static final org.slf4j.Logger LOGGER = dev.lumenmc.inventory.LumenInventory.LOGGER;

    public static void init() {
        ServerConfig.load();
        PayloadTypeRegistry.serverboundPlay().register(PrefsPayload.TYPE, PrefsPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(StoredNotice.TYPE, StoredNotice.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(PrefsPayload.TYPE, (payload, ctx) ->
                ctx.server().execute(() -> PlayerPrefs.set(ctx.player(), payload)));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            PlayerPrefs.forget(handler.getPlayer());
            Notices.forget(handler.getPlayer());
        });
        ServerTickEvents.END_SERVER_TICK.register(Notices::flush);
        CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, environment) ->
                dispatcher.register(net.minecraft.commands.Commands.literal("lumen").then(LumenAutoShulkerCommands.build())));
    }
}
