package dev.lumenmc.inventory.stash.assign;

import dev.lumenmc.inventory.core.Shulkers;
import dev.lumenmc.inventory.core.SpecialItems;
import dev.lumenmc.inventory.core.source.NearbyContainers;
import dev.lumenmc.inventory.stash.data.StashConfig;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

/** "This item goes in this chest": identity of containers, permissions, edits and routing. Server thread only. */
public final class Assignments {
    public static final int MAX_ITEMS = 54;
    public static final int MAX_NAME = 40;
    public static final int MAX_GLOBAL_CHESTS = 2000;
    public static final int MAX_PERSONAL_CHESTS = 500;
    private static final double EDIT_DISTANCE = 10;
    private static final double BURST = 20, REFILL_PER_TICK = 0.25;

    public enum Op { ADD, REMOVE, CONTENTS, ICON, NAME, CLEAR }

    public enum Status {
        OK, DISABLED, BROKEN, NOT_A_CONTAINER, NOT_LOADED, NO_ACCESS, TOO_FAR, BAD_ITEM, TOO_MANY, NOTHING, RATE_LIMITED, SAVE_FAILED
    }

    /** A container as it stands in the world: its lower position and, for a double chest, the other half. */
    public record Site(BlockPos pos, BlockPos other) {}

    private static AssignmentStore store;
    private static MinecraftServer owner;
    private static final Map<UUID, double[]> BUCKETS = new HashMap<>();
    private static final List<Consumer<MinecraftServer>> LISTENERS = new ArrayList<>();

    private Assignments() {}

    public static AssignmentStore store(MinecraftServer server) {
        if (owner != server) {
            owner = server;
            store = AssignmentStore.load(server.getWorldPath(LevelResource.ROOT).resolve("lumeninventory").resolve("assignments.json"));
        }
        return store;
    }

    /** Reads the file again (after fixing a broken one). */
    public static boolean reload(MinecraftServer server) {
        owner = null;
        boolean ok = !store(server).broken();
        changed(server);
        return ok;
    }

    public static void unload() {
        owner = null;
        store = null;
        BUCKETS.clear();
    }

    public static void forget(UUID player) {
        BUCKETS.remove(player);
    }

    public static void onChange(Consumer<MinecraftServer> listener) {
        LISTENERS.add(listener);
    }

    private static void changed(MinecraftServer server) {
        for (Consumer<MinecraftServer> l : LISTENERS) l.accept(server);
    }

    // ---- where containers are ----

    public static ServerLevel level(MinecraftServer server, String dim) {
        Identifier id = Identifier.tryParse(dim);
        return id == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
    }

    public static String dimension(Level level) {
        return level.dimension().identifier().toString();
    }

    public static boolean loaded(ServerLevel level, BlockPos pos) {
        return level != null && level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null;
    }

    /** The storage container at a loaded position, or null. Never loads a chunk. */
    public static Site site(ServerLevel level, BlockPos pos) {
        if (!loaded(level, pos)) return null;
        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof Container) || be.isRemoved() || !StashConfig.get().containerTypes
                .contains(String.valueOf(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be.getType())))) return null;
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof ChestBlock) || state.getValue(ChestBlock.TYPE) == ChestType.SINGLE) {
            return new Site(pos.immutable(), null);
        }
        BlockPos other = pos.relative(ChestBlock.getConnectedDirection(state));
        // the same identity whichever half was used
        return pos.compareTo(other) <= 0 ? new Site(pos.immutable(), other.immutable()) : new Site(other.immutable(), pos.immutable());
    }

    /**
     * Brings every entry whose chunk is loaded up to date: a chest that became double (or single) keeps its rules, a container
     * that is gone is marked missing, one that is back is unmarked. Unloaded entries are left exactly as they are.
     */
    public static AssignmentStore refresh(MinecraftServer server) {
        AssignmentStore s = store(server);
        boolean dirty = false;
        for (AssignmentStore.Chest c : s.chests()) {
            ServerLevel level = level(server, c.dim);
            BlockPos pos = new BlockPos(c.x, c.y, c.z);
            if (!loaded(level, pos)) continue;
            Site at = site(level, pos);
            if (at == null && c.other != null) {
                BlockPos half = new BlockPos(c.other[0], c.other[1], c.other[2]);
                if (!loaded(level, half)) continue;
                at = site(level, half);
            }
            if (at == null) {
                dirty |= !c.missing;
                c.missing = true;
                continue;
            }
            dirty |= c.missing || !same(c, at);
            c.missing = false;
            place(c, at);
        }
        dirty |= mergeDuplicates(s.chests());
        if (dirty) s.save();
        return s;
    }

    private static boolean same(AssignmentStore.Chest c, Site at) {
        boolean other = at.other == null ? c.other == null
                : c.other != null && c.other[0] == at.other.getX() && c.other[1] == at.other.getY() && c.other[2] == at.other.getZ();
        return other && c.x == at.pos.getX() && c.y == at.pos.getY() && c.z == at.pos.getZ();
    }

    private static void place(AssignmentStore.Chest c, Site at) {
        c.x = at.pos.getX();
        c.y = at.pos.getY();
        c.z = at.pos.getZ();
        c.other = at.other == null ? null : new int[]{at.other.getX(), at.other.getY(), at.other.getZ()};
    }

    /** Two entries that turned out to be one chest: items are joined, the first icon and name win. */
    private static boolean mergeDuplicates(List<AssignmentStore.Chest> chests) {
        Map<String, AssignmentStore.Chest> seen = new HashMap<>();
        return chests.removeIf(c -> {
            AssignmentStore.Chest first = seen.putIfAbsent(c.dim + " " + c.x + " " + c.y + " " + c.z, c);
            if (first == null) return false;
            first.global = join(first.global, c.global);
            c.personal.forEach((k, v) -> first.personal.put(k, join(first.personal.get(k), v)));
            return true;
        });
    }

    private static AssignmentStore.Rule join(AssignmentStore.Rule a, AssignmentStore.Rule b) {
        if (a == null) return b;
        if (b == null) return a;
        for (String i : b.items) if (!a.items.contains(i) && a.items.size() < MAX_ITEMS) a.items.add(i);
        if (a.icon.isEmpty()) a.icon = b.icon;
        if (a.name.isEmpty()) a.name = b.name;
        return a;
    }

    /** The entry of a container, or null. */
    public static AssignmentStore.Chest entry(AssignmentStore s, String dim, Site at) {
        AssignmentStore.Chest c = s.find(dim, at.pos.getX(), at.pos.getY(), at.pos.getZ());
        return c != null || at.other == null ? c : s.find(dim, at.other.getX(), at.other.getY(), at.other.getZ());
    }

    // ---- routing ----

    /**
     * For a quick stack: null for an unassigned item, else the positions among {@code nearby} it may go to (maybe none). The
     * player's own assignments of an item replace the global ones.
     */
    public static Function<Item, Set<BlockPos>> routing(ServerPlayer player, List<NearbyContainers.Found> nearby) {
        if (!StashConfig.get().assignments) return item -> null;
        AssignmentStore s = refresh(player.level().getServer());
        if (s.chests().isEmpty()) return item -> null;
        String dim = dimension(player.level());
        Map<AssignmentStore.Chest, BlockPos> here = new HashMap<>();
        for (NearbyContainers.Found f : nearby) {
            Site at = site(player.level(), f.pos());
            AssignmentStore.Chest c = at == null ? null : entry(s, dim, at);
            if (c != null) here.put(c, f.pos());
        }
        String me = player.getUUID().toString();
        Map<String, Set<BlockPos>> own = new HashMap<>(), global = new HashMap<>();
        for (AssignmentStore.Chest c : s.chests()) {
            collect(own, c.rule(me), here.get(c));
            collect(global, c.global, here.get(c));
        }
        return item -> {
            String id = BuiltInRegistries.ITEM.getKey(item).toString();
            Set<BlockPos> mine = own.get(id);
            return mine != null ? mine : global.get(id);
        };
    }

    private static void collect(Map<String, Set<BlockPos>> into, AssignmentStore.Rule rule, BlockPos reachable) {
        if (rule == null) return;
        for (String id : rule.items) {
            Set<BlockPos> set = into.computeIfAbsent(id, k -> new HashSet<>());
            if (reachable != null) set.add(reachable);
        }
    }

    // ---- editing ----

    /** Whether the player may open every part of the container right now. */
    public static boolean mayOpen(ServerPlayer player, ServerLevel level, Site at) {
        if (player.isSpectator()) return false;
        for (BlockPos p : at.other == null ? List.of(at.pos) : List.of(at.pos, at.other)) {
            BlockEntity be = loaded(level, p) ? level.getBlockEntity(p) : null;
            if (be == null || !NearbyContainers.usable(player, level, be)) return false;
            if (level.getBlockState(p).getBlock() instanceof ChestBlock && ChestBlock.isChestBlockedAt(level, p)) return false;
        }
        return true;
    }

    private static boolean take(ServerPlayer player) {
        long now = player.level().getServer().getTickCount();
        double[] b = BUCKETS.computeIfAbsent(player.getUUID(), k -> new double[]{BURST, now});
        b[0] = Math.min(BURST, b[0] + (now - b[1]) * REFILL_PER_TICK);
        b[1] = now;
        if (b[0] < 1) return false;
        b[0]--;
        return true;
    }

    /** An edit asked for by a player (command or client screen): rate limited, in reach and only where they may open. */
    public static Status edit(ServerPlayer player, BlockPos pos, boolean global, Op op, String value) {
        if (!take(player)) return Status.RATE_LIMITED;
        if (!StashConfig.get().assignments) return Status.DISABLED;
        MinecraftServer server = player.level().getServer();
        AssignmentStore s = refresh(server);
        if (s.broken()) return Status.BROKEN;
        ServerLevel level = player.level();
        if (Vec3.atCenterOf(pos).distanceToSqr(player.position()) > EDIT_DISTANCE * EDIT_DISTANCE) return Status.TOO_FAR;
        Site at = site(level, pos);
        if (at == null) return Status.NOT_A_CONTAINER;
        if (!mayOpen(player, level, at)) return Status.NO_ACCESS;

        String who = global ? null : player.getUUID().toString();
        AssignmentStore.Chest chest = entry(s, dimension(level), at);
        AssignmentStore.Rule old = chest == null ? null : chest.rule(who);
        AssignmentStore.Rule rule = old == null ? new AssignmentStore.Rule() : old.copy();
        switch (op) {
            case ADD -> {
                String id = itemId(value);
                if (id == null) return Status.BAD_ITEM;
                if (rule.items.contains(id)) return Status.NOTHING;
                rule.items.add(id);
            }
            case REMOVE -> {
                if (!rule.items.remove(value) && !rule.items.remove(String.valueOf(itemId(value)))) return Status.NOTHING;
            }
            case CONTENTS -> {
                Set<String> ids = new LinkedHashSet<>(rule.items);
                ids.addAll(contents(level, at));
                if (ids.size() == rule.items.size()) return Status.NOTHING;
                rule.items = new ArrayList<>(ids);
            }
            case ICON -> {
                String id = value.isEmpty() ? "" : itemId(value);
                if (id == null) return Status.BAD_ITEM;
                rule.icon = id;
            }
            case NAME -> rule.name = cleanName(value);
            case CLEAR -> {
                if (old == null) return Status.NOTHING;
                rule = new AssignmentStore.Rule();
            }
        }
        return put(server, s, dimension(level), at, chest, who, rule);
    }

    /** Stores a rule (an empty one removes it), within the limits. No permission checks: callers do them. */
    public static Status put(MinecraftServer server, AssignmentStore s, String dim, Site at, AssignmentStore.Chest chest,
                             String who, AssignmentStore.Rule rule) {
        if (rule.items.size() > MAX_ITEMS) return Status.TOO_MANY;
        if (!rule.isEmpty() && (chest == null || chest.rule(who) == null)) {
            long used = s.chests().stream().filter(c -> c.rule(who) != null).count();
            if (used >= (who == null ? MAX_GLOBAL_CHESTS : MAX_PERSONAL_CHESTS)) return Status.TOO_MANY;
        }
        if (chest == null) {
            if (rule.isEmpty()) return Status.NOTHING;
            chest = new AssignmentStore.Chest();
            chest.dim = dim;
            place(chest, at);
            s.chests().add(chest);
        }
        chest.setRule(who, rule);
        boolean saved = s.save();
        changed(server);
        return saved ? Status.OK : Status.SAVE_FAILED;
    }

    /**
     * Removes a rule of a container the player is not standing at: their own always, a global one only when the container is
     * gone or they may open it.
     */
    public static Status remove(ServerPlayer player, BlockPos pos, boolean global) {
        if (!take(player)) return Status.RATE_LIMITED;
        if (!StashConfig.get().assignments) return Status.DISABLED;
        MinecraftServer server = player.level().getServer();
        AssignmentStore s = refresh(server);
        if (s.broken()) return Status.BROKEN;
        ServerLevel level = player.level();
        String who = global ? null : player.getUUID().toString();
        AssignmentStore.Chest chest = s.find(dimension(level), pos.getX(), pos.getY(), pos.getZ());
        if (chest == null || chest.rule(who) == null) return Status.NOTHING;
        if (global && !chest.missing) {
            Site at = site(level, pos);
            if (at == null) return Status.NOT_LOADED;
            if (!mayOpen(player, level, at)) return Status.NO_ACCESS;
        }
        return put(server, s, chest.dim, null, chest, who, new AssignmentStore.Rule());
    }

    /** The item ids a container holds now: what is inside its filled shulker boxes counts, empty boxes do not. */
    public static List<String> contents(ServerLevel level, Site at) {
        Set<String> out = new LinkedHashSet<>();
        for (BlockPos p : at.other == null ? List.of(at.pos) : List.of(at.pos, at.other)) {
            if (!(level.getBlockEntity(p) instanceof Container c)) continue;
            for (int i = 0; i < c.getContainerSize(); i++) {
                ItemStack stack = c.getItem(i);
                if (stack.isEmpty() || SpecialItems.isProtected(stack)) continue;
                if (!Shulkers.isShulkerItem(stack)) {
                    out.add(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
                    continue;
                }
                for (ItemStack in : Shulkers.read(stack)) {
                    if (!in.isEmpty()) out.add(BuiltInRegistries.ITEM.getKey(in.getItem()).toString());
                }
            }
        }
        return new ArrayList<>(out);
    }

    /** The canonical id of an existing item ("iron_ingot" works too), or null. */
    public static String itemId(String raw) {
        Identifier id = raw == null ? null : Identifier.tryParse(raw.trim().toLowerCase(Locale.ROOT));
        if (id == null || !BuiltInRegistries.ITEM.containsKey(id) || BuiltInRegistries.ITEM.getValue(id) == Items.AIR) return null;
        return id.toString();
    }

    /** No control characters or format codes, at most {@link #MAX_NAME} characters. */
    public static String cleanName(String raw) {
        if (raw == null) return "";
        StringBuilder b = new StringBuilder();
        raw.codePoints().filter(c -> !Character.isISOControl(c) && c != '§' && Character.getType(c) != Character.FORMAT
                && Character.getType(c) != Character.SURROGATE).forEach(b::appendCodePoint);
        String s = b.toString().strip();
        if (s.codePointCount(0, s.length()) > MAX_NAME) s = s.substring(0, s.offsetByCodePoints(0, MAX_NAME)).strip();
        return s;
    }
}
