package dev.lumenmc.inventory.chest;

import dev.lumenmc.inventory.chest.command.ChestCommands;
import dev.lumenmc.inventory.chest.data.ModConfig;
import dev.lumenmc.inventory.chest.filter.ItemMatcher;
import dev.lumenmc.inventory.chest.group.GroupMode;
import dev.lumenmc.inventory.chest.group.Grouper;
import dev.lumenmc.inventory.chest.job.OrganizeJob;
import dev.lumenmc.inventory.chest.net.CancelPayload;
import dev.lumenmc.inventory.chest.net.ProgressPayload;
import dev.lumenmc.inventory.chest.net.RequestPayload;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Moves the contents of nearby chests into the player's shulker boxes. */
public final class ChestModule {
    public static final String MOD_ID = "lumenchesttoshulker";
    public static final org.slf4j.Logger LOGGER = dev.lumenmc.inventory.LumenInventory.LOGGER;
    private static final Map<UUID, OrganizeJob> JOBS = new HashMap<>();
    private static final Map<UUID, Long> COOLDOWN = new HashMap<>();

    public static void init() {
        ModConfig.load();
        Grouper.reload(ModConfig.get());
        PayloadTypeRegistry.serverboundPlay().register(RequestPayload.TYPE, RequestPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(CancelPayload.TYPE, CancelPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(ProgressPayload.TYPE, ProgressPayload.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(RequestPayload.TYPE, (payload, context) ->
                context.server().execute(() -> start(context.player(), payload)));
        ServerPlayNetworking.registerGlobalReceiver(CancelPayload.TYPE, (payload, context) ->
                context.server().execute(() -> {
                    OrganizeJob job = JOBS.remove(context.player().getUUID());
                    if (job != null) job.cancel();
                }));


        CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, environment) ->
                dispatcher.register(net.minecraft.commands.Commands.literal("lumen").then(ChestCommands.build())));

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (JOBS.isEmpty()) return;
            JOBS.values().removeIf(job -> {
                job.tick();
                return job.isFinished();
            });
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            OrganizeJob job = JOBS.remove(handler.getPlayer().getUUID());
            if (job != null) job.cancel();
            COOLDOWN.remove(handler.getPlayer().getUUID());
        });
    }

    /** Re-reads the config file and rebuilds the category rules (used by /lumen chesttoshulker reload). */
    public static void reloadConfig() {
        ModConfig.load();
        Grouper.reload(ModConfig.get());
    }

    /** Rebuilds the category and filter rules from the in-memory config (after /lumen chesttoshulker set). */
    public static void reloadConfigRules() {
        Grouper.reload(ModConfig.get());
    }

    /** True while the player has a running job (used by tests). */
    public static boolean hasJob(UUID id) {
        return JOBS.containsKey(id);
    }

    /** Starts a job without cooldown or networking; progress goes to {@code reporter}. */
    public static void startJob(ServerPlayer player, OrganizeJob.Options options,
                                java.util.function.Consumer<ProgressPayload> reporter) {
        if (JOBS.containsKey(player.getUUID())) return;
        JOBS.put(player.getUUID(), new OrganizeJob(player, options, reporter));
    }

    static void start(ServerPlayer player, RequestPayload req) {
        UUID id = player.getUUID();
        if (JOBS.containsKey(id) || !player.isAlive() || player.isSpectator()) return;
        ModConfig cfg = ModConfig.get();
        if (!cfg.enabled) {
            player.sendSystemMessage(Component.translatable("lumenchesttoshulker.disabled"), true);
            return;
        }
        if (cfg.disabledDimensions.contains(player.level().dimension().identifier().toString())) {
            player.sendSystemMessage(Component.translatable("lumenchesttoshulker.disabled_here"), true);
            return;
        }
        long now = player.level().getGameTime();
        Long until = COOLDOWN.get(id);
        if (until != null && now < until) {
            player.sendSystemMessage(Component.translatable("lumenchesttoshulker.cooldown"), true);
            return;
        }
        COOLDOWN.put(id, now + ModConfig.get().cooldownTicks);
        var options = new OrganizeJob.Options(GroupMode.byOrdinal(req.mode()), req.radius(), req.mixOverflow(),
                ItemMatcher.parseString(req.include()), ItemMatcher.parseString(req.exclude()));
        startJob(player, options, p -> {
            if (ServerPlayNetworking.canSend(player, ProgressPayload.TYPE)) ServerPlayNetworking.send(player, p);
        });
    }
}
