package dev.lumenmc.inventory.restock;

import com.google.gson.reflect.TypeToken;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.lumenmc.inventory.core.ConfigFiles;
import dev.lumenmc.inventory.core.JsonFile;
import dev.lumenmc.inventory.restock.net.RestockPrefsPayload;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * AutoRestock. restock-server.json holds the defaults for players without the client mod and the limits for everyone; a player
 * with the mod sends their own choices, and one without it can change the main ones with {@code /autorestock}.
 */
public final class RestockModule {
    public static final JsonFile<RestockSettings> SERVER = new JsonFile<>(() -> ConfigFiles.file("restock-server.json"),
            RestockSettings.class, RestockSettings::new, RestockSettings::fix);

    /** What a player without the client mod changed with the command; null = the server's default. */
    public static final class Choice {
        Boolean enabled;
        Boolean offhand;
        Integer threshold;
        Boolean tools;
    }

    private static final JsonFile<Map<String, Choice>> CHOICES = new JsonFile<>(() -> ConfigFiles.file("restock-players.json"),
            new TypeToken<HashMap<String, Choice>>() {}.getType(), HashMap::new, m -> m);

    private static final Map<UUID, RestockSettings> CLIENT = new ConcurrentHashMap<>();

    private RestockModule() {}

    public static void init() {
        SERVER.load();
        CHOICES.load();
        PayloadTypeRegistry.serverboundPlay().register(RestockPrefsPayload.TYPE, RestockPrefsPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(RestockPrefsPayload.TYPE, (payload, ctx) ->
                ctx.server().execute(() -> setClient(ctx.player().getUUID(), payload.settings())));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            CLIENT.remove(handler.getPlayer().getUUID());
            AutoRestock.forget(handler.getPlayer().getUUID());
        });
        ServerTickEvents.END_SERVER_TICK.register(AutoRestock::tick);
        CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, environment) -> dispatcher.register(command()));
    }

    /** The choices a client with the mod sent (null forgets them). */
    public static void setClient(UUID id, RestockSettings settings) {
        if (settings == null) CLIENT.remove(id);
        else CLIENT.put(id, settings);
    }

    /** What applies to this player now: their choices within the server's limits. */
    public static RestockSettings effective(ServerPlayer p) {
        RestockSettings server = SERVER.get();
        RestockSettings own = CLIENT.get(p.getUUID());
        RestockSettings out = (own != null ? own : server).copy();
        if (own == null) {
            Choice c = CHOICES.get().get(p.getUUID().toString());
            if (c != null) {
                if (c.enabled != null) out.enabled = c.enabled;
                if (c.offhand != null) out.offhand = c.offhand;
                if (c.threshold != null) out.threshold = Math.max(0, Math.min(c.threshold, RestockSettings.MAX_THRESHOLD));
                if (c.tools != null) out.tools = c.tools;
            }
        } else {
            out.sources.retainAll(server.sources);
            for (String e : server.excludedItems) if (!out.excludedItems.contains(e)) out.excludedItems.add(e);
        }
        out.enabled &= server.enabled;
        // the older LumenTidyUp switches stay as server-wide vetoes
        var tidy = dev.lumenmc.inventory.tidyup.server.ServerConfig.get();
        if (!tidy.backpackRefill) out.sources.remove("backpack");
        if (!tidy.backpackRefill || !tidy.backpackRefillShulkers) out.sources.remove("backpack_shulkers");
        return out;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("autorestock")
                .executes(ctx -> status(ctx))
                .then(Commands.literal("on").executes(ctx -> choose(ctx, c -> c.enabled = true)))
                .then(Commands.literal("off").executes(ctx -> choose(ctx, c -> c.enabled = false)))
                .then(Commands.literal("offhand").then(Commands.argument("value", BoolArgumentType.bool())
                        .executes(ctx -> choose(ctx, c -> c.offhand = BoolArgumentType.getBool(ctx, "value")))))
                .then(Commands.literal("tools").then(Commands.argument("value", BoolArgumentType.bool())
                        .executes(ctx -> choose(ctx, c -> c.tools = BoolArgumentType.getBool(ctx, "value")))))
                .then(Commands.literal("threshold").then(Commands.argument("count", IntegerArgumentType.integer(0, RestockSettings.MAX_THRESHOLD))
                        .executes(ctx -> choose(ctx, c -> c.threshold = IntegerArgumentType.getInteger(ctx, "count")))))
                .then(Commands.literal("reload").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)).executes(ctx -> {
                    boolean ok = SERVER.load();
                    ctx.getSource().sendSuccess(() -> Component.literal(ok ? "restock-server.json reloaded." : "restock-server.json is broken; keeping the previous settings."), true);
                    return ok ? 1 : 0;
                }));
    }

    private static int choose(CommandContext<CommandSourceStack> ctx, Consumer<Choice> change) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        change.accept(CHOICES.get().computeIfAbsent(p.getUUID().toString(), k -> new Choice()));
        CHOICES.save();
        return status(ctx);
    }

    private static int status(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        RestockSettings s = effective(p);
        String key = CLIENT.containsKey(p.getUUID()) ? "lumeninventory.restock.status_client" : "lumeninventory.restock.status";
        String fallback = CLIENT.containsKey(p.getUUID())
                ? "AutoRestock: %s, off hand %s, threshold %s, tools %s (set in the mod's options)"
                : "AutoRestock: %s, off hand %s, threshold %s, tools %s";
        ctx.getSource().sendSuccess(() -> Component.translatableWithFallback(key, fallback, s.enabled, s.offhand, s.threshold, s.tools), false);
        return 1;
    }
}
