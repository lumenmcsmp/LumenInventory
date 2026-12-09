package dev.lumenmc.inventory.craft;

import com.google.gson.reflect.TypeToken;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.lumenmc.inventory.core.ConfigFiles;
import dev.lumenmc.inventory.core.JsonFile;
import dev.lumenmc.inventory.craft.net.CraftExtrasPayload;
import dev.lumenmc.inventory.craft.net.CraftPeekPayload;
import dev.lumenmc.inventory.craft.net.CraftPrefsPayload;
import dev.lumenmc.inventory.tidyup.server.LockMasks;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractCraftingMenu;

/** Crafting with what is in shulker boxes, backpacks and (at a table) nearby containers. See {@link ShulkerCrafting}. */
public final class CraftModule {
    public static final JsonFile<CraftSettings> SERVER = new JsonFile<>(() -> ConfigFiles.file("craft-server.json"),
            CraftSettings.class, CraftSettings::serverDefaults, CraftSettings::fix);
    /** What players without the client mod chose with the command. */
    private static final JsonFile<Map<String, CraftSettings>> CHOICES = new JsonFile<>(() -> ConfigFiles.file("craft-players.json"),
            new TypeToken<HashMap<String, CraftSettings>>() {}.getType(), HashMap::new, m -> {
                m.values().removeIf(java.util.Objects::isNull);
                m.values().forEach(CraftSettings::fix);
                return m;
            });
    private static final Map<UUID, CraftSettings> CLIENT = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> PEEKED = new HashMap<>();
    private static final int PEEK_COOLDOWN = 4;

    private CraftModule() {}

    public static void init() {
        SERVER.load();
        CHOICES.load();
        PayloadTypeRegistry.serverboundPlay().register(CraftPrefsPayload.TYPE, CraftPrefsPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(CraftPeekPayload.TYPE, CraftPeekPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(CraftExtrasPayload.TYPE, CraftExtrasPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(CraftPrefsPayload.TYPE, (payload, ctx) ->
                ctx.server().execute(() -> setClient(ctx.player().getUUID(), payload.settings())));
        ServerPlayNetworking.registerGlobalReceiver(CraftPeekPayload.TYPE, (payload, ctx) ->
                ctx.server().execute(() -> peek(ctx.player(), payload.containerId())));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            CLIENT.remove(handler.getPlayer().getUUID());
            PEEKED.remove(handler.getPlayer().getUUID());
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, environment) -> dispatcher.register(command()));
    }

    public static void setClient(UUID id, CraftSettings settings) {
        if (settings == null) CLIENT.remove(id);
        else CLIENT.put(id, settings);
    }

    public static CraftSettings effective(ServerPlayer p) {
        CraftSettings own = CLIENT.get(p.getUUID());
        if (own == null) own = CHOICES.get().get(p.getUUID().toString());
        return CraftSettings.effective(SERVER.get(), own == null ? new CraftSettings() : own);
    }

    private static void peek(ServerPlayer p, int containerId) {
        long now = p.level().getGameTime();
        Long last = PEEKED.get(p.getUUID());
        if (last != null && now - last < PEEK_COOLDOWN && now >= last) return;
        PEEKED.put(p.getUUID(), now);
        if (p.isSpectator() || !(p.containerMenu instanceof AbstractCraftingMenu menu) || menu.containerId != containerId) return;
        if (ServerPlayNetworking.canSend(p, CraftExtrasPayload.TYPE)) {
            ServerPlayNetworking.send(p, new CraftExtrasPayload(containerId, extras(p, menu)));
        }
    }

    /** What the recipe book may count besides the inventory. */
    public static Map<net.minecraft.world.item.Item, Integer> extras(ServerPlayer p, AbstractCraftingMenu menu) {
        CraftSettings settings = effective(p);
        if (!settings.enabled || p.isCreative()) return Map.of();
        return ShulkerCrafting.extras(ShulkerCrafting.open(p, menu, settings, LockMasks.get(p.getUUID())), settings);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("lumencraft")
                .executes(CraftModule::status)
                .then(Commands.literal("on").executes(ctx -> choose(ctx, s -> s.enabled = true)))
                .then(Commands.literal("off").executes(ctx -> choose(ctx, s -> s.enabled = false)))
                .then(Commands.literal("containers").then(Commands.argument("value", BoolArgumentType.bool())
                        .executes(ctx -> choose(ctx, s -> s.containers = BoolArgumentType.getBool(ctx, "value")))))
                .then(Commands.literal("reload").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)).executes(ctx -> {
                    boolean ok = SERVER.load();
                    ctx.getSource().sendSuccess(() -> Component.literal(ok ? "craft-server.json reloaded." : "craft-server.json is broken; keeping the previous settings."), true);
                    return ok ? 1 : 0;
                }));
    }

    private static int choose(CommandContext<CommandSourceStack> ctx, Consumer<CraftSettings> change) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        change.accept(CHOICES.get().computeIfAbsent(p.getUUID().toString(), k -> new CraftSettings()));
        CHOICES.save();
        return status(ctx);
    }

    private static int status(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        CraftSettings s = effective(p);
        boolean mod = CLIENT.containsKey(p.getUUID());
        ctx.getSource().sendSuccess(() -> Component.translatableWithFallback(
                mod ? "lumeninventory.craft.status_client" : "lumeninventory.craft.status",
                mod ? "Crafting from shulkers: %s, nearby containers %s (set in the mod's options)" : "Crafting from shulkers: %s, nearby containers %s",
                s.enabled, s.containers), false);
        return 1;
    }
}
