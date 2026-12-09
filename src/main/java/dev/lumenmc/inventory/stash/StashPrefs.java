package dev.lumenmc.inventory.stash;

import com.google.gson.reflect.TypeToken;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.lumenmc.inventory.core.ConfigFiles;
import dev.lumenmc.inventory.core.JsonFile;
import dev.lumenmc.inventory.stash.data.StashConfig;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;

/**
 * Where each player's quick stack takes from: what the client mod sent, else what they chose with
 * {@code /quickstack backpack|shulkers true|false}, else the server's defaults. The server can always veto the backpack.
 */
public final class StashPrefs {
    public record Choice(boolean backpack, boolean inventoryShulkers) {}

    /** What a player without the client mod chose; null = the server's default. */
    public static final class Saved {
        public Boolean backpack;
        public Boolean shulkers;
    }

    private static final JsonFile<Map<String, Saved>> SAVED = new JsonFile<>(() -> ConfigFiles.file("stash-players.json"),
            new TypeToken<HashMap<String, Saved>>() {}.getType(), HashMap::new, m -> m);
    private static final Map<UUID, Choice> CLIENT = new ConcurrentHashMap<>();

    private StashPrefs() {}

    static void load() {
        SAVED.load();
    }

    public static void setClient(UUID player, Choice choice) {
        if (choice == null) CLIENT.remove(player);
        else CLIENT.put(player, choice);
    }

    public static Choice effective(UUID player) {
        StashConfig cfg = StashConfig.get();
        Choice own = CLIENT.get(player);
        if (own == null) {
            Saved s = SAVED.get().get(player.toString());
            own = new Choice(s == null || s.backpack == null || s.backpack,
                    s == null || s.shulkers == null ? cfg.stackInventoryShulkers : s.shulkers);
        }
        return new Choice(own.backpack() && cfg.stackBackpack, own.inventoryShulkers());
    }

    static LiteralArgumentBuilder<CommandSourceStack> command(String name, BiConsumer<Saved, Boolean> set) {
        return Commands.literal(name).then(Commands.argument("value", BoolArgumentType.bool()).executes(ctx -> {
            ServerPlayer p = ctx.getSource().getPlayerOrException();
            set.accept(SAVED.get().computeIfAbsent(p.getUUID().toString(), k -> new Saved()), BoolArgumentType.getBool(ctx, "value"));
            SAVED.save();
            Choice c = effective(p.getUUID());
            ctx.getSource().sendSuccess(() -> Lang.text(p.clientInformation().language(), "lumenstashrange.prefs",
                    c.backpack(), c.inventoryShulkers()), false);
            return 1;
        }));
    }
}
