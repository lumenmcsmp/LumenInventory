package dev.lumenmc.inventory.stash;

import com.mojang.brigadier.Command;
import dev.lumenmc.inventory.stash.command.StashCommands;
import dev.lumenmc.inventory.stash.data.StashConfig;
import dev.lumenmc.inventory.stash.logic.StashService;
import dev.lumenmc.inventory.stash.net.StashInfo;
import dev.lumenmc.inventory.stash.net.StashPrefsPayload;
import dev.lumenmc.inventory.stash.net.StashRequest;
import dev.lumenmc.inventory.stash.net.StashResult;
import dev.lumenmc.inventory.stash.net.UnloadRequest;
import dev.lumenmc.inventory.stash.logic.ShulkerUnloader;
import dev.lumenmc.inventory.stash.logic.Unloadable;
import dev.lumenmc.inventory.stash.net.UnloadAllowed;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Quick stack and restock with the containers in range, and the unload button. */
public final class StashModule {
    public static final String MOD_ID = "lumenstashrange";
    public static final org.slf4j.Logger LOGGER = dev.lumenmc.inventory.LumenInventory.LOGGER;
    private static final Map<UUID, Long> COOLDOWN = new HashMap<>();

    /** Last window each player was told about (see {@link UnloadAllowed}). */
    private static final Map<UUID, Integer> WINDOW = new HashMap<>();

    public static void init() {
        StashConfig.load();
        StashPrefs.load();
        dev.lumenmc.inventory.stash.assign.AssignSync.init();
        PayloadTypeRegistry.serverboundPlay().register(StashPrefsPayload.TYPE, StashPrefsPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(StashPrefsPayload.TYPE, (payload, context) -> context.server().execute(() ->
                StashPrefs.saveFromClient(context.player().getUUID(), new StashPrefs.Choice(payload.backpack(), payload.inventoryShulkers()))));
        PayloadTypeRegistry.clientboundPlay().register(UnloadAllowed.TYPE, UnloadAllowed.CODEC);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) announceWindow(p);
        });
        PayloadTypeRegistry.serverboundPlay().register(StashRequest.TYPE, StashRequest.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(UnloadRequest.TYPE, UnloadRequest.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(StashResult.TYPE, StashResult.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(StashInfo.TYPE, StashInfo.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(StashRequest.TYPE, (payload, context) ->
                context.server().execute(() -> handle(context.player(), payload.mode(), payload.lockedMask(), payload.itemId())));
        ServerPlayNetworking.registerGlobalReceiver(UnloadRequest.TYPE, (payload, context) ->
                context.server().execute(() -> unload(context.player(), payload.lockedMask())));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> sendInfo(handler.getPlayer()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            COOLDOWN.remove(handler.getPlayer().getUUID());
            StashPrefs.setClient(handler.getPlayer().getUUID(), null);
            StashService.forget(handler.getPlayer().getUUID());
            WINDOW.remove(handler.getPlayer().getUUID());
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, environment) -> {
            dispatcher.register(Commands.literal("lumen").then(StashCommands.build()));
            // always registered; the `commands` option is checked live so /lumen stash set commands false takes effect at once
            dispatcher.register(Commands.literal("lumen").then(Commands.literal("quickstack").requires(src -> StashConfig.get().commands).executes(ctx -> {
                handle(ctx.getSource().getPlayerOrException(), StashService.STACK, 0L, "");
                return Command.SINGLE_SUCCESS;
            })
                    .then(StashPrefs.command("backpack", (c, v) -> c.backpack = v))
                    .then(StashPrefs.command("shulkers", (c, v) -> c.shulkers = v))));
            dispatcher.register(Commands.literal("lumen").then(Commands.literal("restock").requires(src -> StashConfig.get().commands).executes(ctx -> {
                handle(ctx.getSource().getPlayerOrException(), StashService.RESTOCK, 0L, "");
                return Command.SINGLE_SUCCESS;
            })));
        });
    }

    private static void announceWindow(ServerPlayer p) {
        int id = p.containerMenu.containerId;
        Integer last = WINDOW.put(p.getUUID(), id);
        if (last != null && last == id) return;
        if (StashConfig.get().enabled) dev.lumenmc.inventory.stash.assign.AssignSync.windowOpened(p);
        if (StashConfig.get().enabled && Unloadable.of(p.containerMenu) != null && ServerPlayNetworking.canSend(p, UnloadAllowed.TYPE)) {
            ServerPlayNetworking.send(p, new UnloadAllowed(id));
        }
    }

    /** Used by the server test. */
    public static void forgetCooldown(UUID player) {
        COOLDOWN.remove(player);
    }

    /** Tells a client with the mod what this server allows (range, cap, cooldown). Others are skipped. */
    public static void sendInfo(ServerPlayer player) {
        if (!ServerPlayNetworking.canSend(player, StashInfo.TYPE)) return;
        StashConfig c = StashConfig.get();
        ServerPlayNetworking.send(player, new StashInfo(c.range, c.maxRange, c.cooldownTicks, c.stackHotbar));
    }

    /** Sends the current limits to every online client with the mod (after a config change). */
    public static void broadcastInfo(net.minecraft.server.MinecraftServer server) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            sendInfo(p);
            server.getCommands().sendCommands(p); // /lumen quickstack and /lumen restock appear or vanish with the `commands` option
        }
    }

    /** Validates, runs the job, answers with a packet (if the client has the mod) and an action bar line. */
    public static StashResult handle(ServerPlayer player, int mode, long lockedMask, String itemId) {
        // items a quick stack takes out of the hotbar were not used up
        dev.lumenmc.inventory.restock.AutoRestock.forget(player.getUUID());
        if (!player.isAlive() || player.isSpectator() || player.hasDisconnected() || (mode != StashService.STACK && mode != StashService.RESTOCK)) return null;
        StashConfig cfg = StashConfig.get();
        if (!cfg.enabled) {
            tell(player, "lumenstashrange.disabled");
            return null;
        }
        if (cfg.disabledDimensions.contains(player.level().dimension().identifier().toString())) {
            tell(player, "lumenstashrange.disabled_here");
            return null;
        }
        long now = player.level().getGameTime();
        Long until = COOLDOWN.get(player.getUUID());
        if (until != null && now < until) {
            tell(player, "lumenstashrange.cooldown"); // say so instead of silently doing nothing
            return null;
        }
        // without the assignments we could put things in the wrong chest: refuse until the file is fixed
        if (mode == StashService.STACK && cfg.assignments
                && dev.lumenmc.inventory.stash.assign.Assignments.store(player.level().getServer()).broken()) {
            player.sendSystemMessage(text(player, "lumenstashrange.assign.broken_stack"));
            return null;
        }
        COOLDOWN.put(player.getUUID(), now + cfg.cooldownTicks);

        StashService.Run run = StashService.run(player, mode, lockedMask, itemId == null ? "" : itemId);
        StashResult result = run.result();
        if (ServerPlayNetworking.canSend(player, StashResult.TYPE)) ServerPlayNetworking.send(player, result);
        if (cfg.showMessages) {
            player.sendSystemMessage(text(player, result.messageKey(), result.messageArgs()), true);
        }
        if (!run.heldBack().isEmpty()) {
            // said even with showMessages off: the player has to know these were not stored
            net.minecraft.network.chat.MutableComponent list = Component.empty();
            int n = 0;
            for (var e : run.heldBack().entrySet()) {
                if (n == 6) {
                    list.append(" +" + (run.heldBack().size() - 6));
                    break;
                }
                list.append(n++ == 0 ? "" : ", ").append(Component.translatable(e.getKey().getDescriptionId())).append(" x" + e.getValue());
            }
            player.sendSystemMessage(text(player, "lumenstashrange.assign.held", list));
        }
        return result;
    }

    /**
     * The unload button: with a placed chest, double chest, barrel or shulker box open, empties up to two full shulker boxes
     * of the inventory into it. Shares the cooldown, the switches and the item blacklist with the quick stack.
     */
    public static void unload(ServerPlayer player, long lockedMask) {
        if (!player.isAlive() || player.isSpectator() || player.hasDisconnected()) return;
        StashConfig cfg = StashConfig.get();
        if (!cfg.enabled) {
            tell(player, "lumenstashrange.disabled");
            return;
        }
        if (cfg.disabledDimensions.contains(player.level().dimension().identifier().toString())) {
            tell(player, "lumenstashrange.disabled_here");
            return;
        }
        net.minecraft.world.inventory.AbstractContainerMenu menu = player.containerMenu;
        net.minecraft.world.Container target = Unloadable.of(menu);
        if (target == null || !menu.stillValid(player)) return;
        long now = player.level().getGameTime();
        Long until = COOLDOWN.get(player.getUUID());
        if (until != null && now < until) {
            tell(player, "lumenstashrange.cooldown");
            return;
        }
        COOLDOWN.put(player.getUUID(), now + Math.min(cfg.cooldownTicks, 10));
        dev.lumenmc.inventory.core.backpack.BackpackBridge.restoreHand(player);
        ShulkerUnloader.Result r = ShulkerUnloader.unload(player.getInventory(), i -> i < 36 && (lockedMask & (1L << i)) == 0,
                target,
                s -> !dev.lumenmc.inventory.core.SpecialItems.isBackpack(s)
                        && !cfg.blacklist.contains(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem()).toString()));
        menu.broadcastChanges();
        player.sendSystemMessage(switch (r.status()) {
            case NO_SHULKERS -> text(player, "lumenstashrange.unload.no_shulkers");
            case CHEST_FULL -> text(player, "lumenstashrange.unload.chest_full");
            case OK -> text(player, "lumenstashrange.unload.done", r.moved(), r.shulkers());
        }, true);
    }

    private static Component text(ServerPlayer player, String key, Object... args) {
        return Lang.text(player.clientInformation().language(), key, args);
    }

    private static void tell(ServerPlayer player, String key) {
        if (StashConfig.get().showMessages) player.sendSystemMessage(text(player, key), true);
    }
}
