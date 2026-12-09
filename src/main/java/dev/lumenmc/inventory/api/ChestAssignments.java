package dev.lumenmc.inventory.api;

import dev.lumenmc.inventory.stash.assign.AssignmentStore;
import dev.lumenmc.inventory.stash.assign.Assignments;
import dev.lumenmc.inventory.stash.data.StashConfig;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/**
 * Public API of the "this item goes in this chest" assignments, for other server mods. See docs/API.md.
 *
 * <p>Every method must be called on the server thread (use {@code server.execute(...)} from an HTTP thread) and throws
 * {@link IllegalStateException} otherwise. No player permissions are checked here: whoever exposes this decides who may read
 * or change what. Moving items still checks the player's access when the quick stack runs.
 */
public final class ChestAssignments {
    private ChestAssignments() {}

    private static AssignmentStore store(MinecraftServer server) {
        if (!server.isSameThread()) throw new IllegalStateException("ChestAssignments must be used on the server thread");
        return Assignments.refresh(server);
    }

    /** False when assignments are switched off or the file is broken. */
    public static boolean available(MinecraftServer server) {
        return !store(server).broken() && StashConfig.get().assignments;
    }

    public static List<ChestAssignment> global(MinecraftServer server) {
        return list(server, null);
    }

    public static List<ChestAssignment> personal(MinecraftServer server, UUID player) {
        if (player == null) throw new IllegalArgumentException("player");
        return list(server, player);
    }

    /** Players with at least one rule of their own. */
    public static Set<UUID> owners(MinecraftServer server) {
        Set<UUID> out = new LinkedHashSet<>();
        for (AssignmentStore.Chest c : store(server).chests()) {
            for (String id : c.personal.keySet()) {
                try {
                    out.add(UUID.fromString(id));
                } catch (IllegalArgumentException ignored) {
                    // a hand-edited key that is no UUID
                }
            }
        }
        return out;
    }

    /** The rule of one container ({@code pos} may be either half). {@code owner} null reads the global rule. */
    public static Optional<ChestAssignment> get(MinecraftServer server, String dimension, BlockPos pos, UUID owner) {
        AssignmentStore.Chest c = store(server).find(dimension, pos.getX(), pos.getY(), pos.getZ());
        return c == null || c.rule(key(owner)) == null ? Optional.empty() : Optional.of(view(server, c, owner));
    }

    /**
     * Creates or replaces a rule. Passing no items, no icon and no name removes it. A container that has no rules yet must be
     * loaded, so it can be checked.
     */
    public static AssignmentResult set(MinecraftServer server, String dimension, BlockPos pos, UUID owner, List<String> items,
                                       String icon, String name) {
        AssignmentStore s = store(server);
        if (!StashConfig.get().assignments) return failed(AssignmentResult.Status.DISABLED);
        if (s.broken()) return failed(AssignmentResult.Status.BROKEN);
        ServerLevel level = Assignments.level(server, dimension);
        if (level == null) return failed(AssignmentResult.Status.UNKNOWN_DIMENSION);
        AssignmentStore.Rule rule = new AssignmentStore.Rule();
        for (String raw : items) {
            String id = Assignments.itemId(raw);
            if (id == null) return failed(AssignmentResult.Status.BAD_ITEM);
            if (!rule.items.contains(id)) rule.items.add(id);
        }
        if (icon != null && !icon.isEmpty()) {
            rule.icon = Assignments.itemId(icon);
            if (rule.icon == null) return failed(AssignmentResult.Status.BAD_ITEM);
        }
        rule.name = Assignments.cleanName(name);

        Assignments.Site at = Assignments.site(level, pos);
        AssignmentStore.Chest chest = at != null ? Assignments.entry(s, dimension, at)
                : s.find(dimension, pos.getX(), pos.getY(), pos.getZ());
        if (chest == null && at == null) {
            return failed(Assignments.loaded(level, pos) ? AssignmentResult.Status.NOT_A_CONTAINER : AssignmentResult.Status.NOT_LOADED);
        }
        Assignments.Status status = Assignments.put(server, s, dimension, at, chest, key(owner), rule);
        AssignmentStore.Chest now = at != null ? Assignments.entry(s, dimension, at) : s.find(dimension, pos.getX(), pos.getY(), pos.getZ());
        return new AssignmentResult(AssignmentResult.Status.valueOf(status.name()),
                now == null || now.rule(key(owner)) == null ? null : view(server, now, owner));
    }

    /** Removes a rule, loaded or not. */
    public static AssignmentResult remove(MinecraftServer server, String dimension, BlockPos pos, UUID owner) {
        AssignmentStore s = store(server);
        if (!StashConfig.get().assignments) return failed(AssignmentResult.Status.DISABLED);
        if (s.broken()) return failed(AssignmentResult.Status.BROKEN);
        AssignmentStore.Chest c = s.find(dimension, pos.getX(), pos.getY(), pos.getZ());
        if (c == null || c.rule(key(owner)) == null) return failed(AssignmentResult.Status.NOTHING);
        Assignments.Status status = Assignments.put(server, s, dimension, null, c, key(owner), new AssignmentStore.Rule());
        return new AssignmentResult(AssignmentResult.Status.valueOf(status.name()), null);
    }

    private static AssignmentResult failed(AssignmentResult.Status status) {
        return new AssignmentResult(status, null);
    }

    private static String key(UUID owner) {
        return owner == null ? null : owner.toString();
    }

    private static List<ChestAssignment> list(MinecraftServer server, UUID owner) {
        List<ChestAssignment> out = new ArrayList<>();
        for (AssignmentStore.Chest c : store(server).chests()) if (c.rule(key(owner)) != null) out.add(view(server, c, owner));
        return out;
    }

    private static ChestAssignment view(MinecraftServer server, AssignmentStore.Chest c, UUID owner) {
        AssignmentStore.Rule r = c.rule(key(owner));
        BlockPos pos = new BlockPos(c.x, c.y, c.z);
        ChestState state = c.missing ? ChestState.MISSING
                : Assignments.loaded(Assignments.level(server, c.dim), pos) ? ChestState.PRESENT : ChestState.UNLOADED;
        return new ChestAssignment(c.dim, pos, c.other == null ? null : new BlockPos(c.other[0], c.other[1], c.other[2]), owner,
                List.copyOf(r.items), r.icon, r.name, state);
    }
}
