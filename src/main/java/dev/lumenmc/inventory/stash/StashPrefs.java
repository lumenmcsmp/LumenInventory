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
 * {@code /lumen quickstack backpack|shulkers true|false}, else the server's defaults. The server can always veto the backpack.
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
            own = resolve(s, cfg);
        }
        return new Choice(own.backpack() && cfg.stackBackpack, own.inventoryShulkers());
    }

    /** What a player's saved choices (null = never chose) mean under these server defaults, before the server veto. */
    public static Choice resolve(Saved s, StashConfig cfg) {
        return new Choice(s == null || s.backpack == null ? !cfg.ignoreBackpackByDefault : s.backpack,
                s == null || s.shulkers == null ? cfg.stackInventoryShulkers : s.shulkers);
    }

    /** A client with the mod chose these in its options: kept on the server, so the choice survives without the mod too. */
    public static void saveFromClient(UUID player, Choice choice) {
        CLIENT.remove(player);
        Saved s = SAVED.get().computeIfAbsent(player.toString(), k -> new Saved());
        // a client may repeat this packet as often as it likes: only a real change touches the disk
        if (Boolean.valueOf(choice.backpack()).equals(s.backpack) && Boolean.valueOf(choice.inventoryShulkers()).equals(s.shulkers)) return;
        s.backpack = choice.backpack();
        s.shulkers = choice.inventoryShulkers();
        SAVED.save();
    }

    /** What the player saved for the backpack, or null when they never chose. Used by tests. */
    public static Boolean savedBackpack(UUID player) {
        Saved s = SAVED.get().get(player.toString());
        return s == null ? null : s.backpack;
    }

    static LiteralArgumentBuilder<CommandSourceStack> command(String name, BiConsumer<Saved, Boolean> set) {
        return Commands.literal(name).then(Commands.argument("value", BoolArgumentType.bool()).executes(ctx -> {
            ServerPlayer p = ctx.getSource().getPlayerOrException();
            CLIENT.remove(p.getUUID()); // the command is the latest word
            set.accept(SAVED.get().computeIfAbsent(p.getUUID().toString(), k -> new Saved()), BoolArgumentType.getBool(ctx, "value"));
            SAVED.save();
            Choice c = effective(p.getUUID());
            ctx.getSource().sendSuccess(() -> Lang.text(p.clientInformation().language(), "lumenstashrange.prefs",
                    c.backpack(), c.inventoryShulkers()), false);
            return 1;
        }));
    }
}
