package dev.lumenmc.inventory.stash.logic;

import dev.lumenmc.inventory.core.Kind;
import dev.lumenmc.inventory.core.SpecialItems;
import dev.lumenmc.inventory.core.backpack.BackpackBridge;
import dev.lumenmc.inventory.core.source.NearbyContainers;
import dev.lumenmc.inventory.stash.data.StashConfig;
import dev.lumenmc.inventory.stash.net.StashResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntPredicate;
import java.util.function.Predicate;

/** Finds storage near a player and runs a stack/restock pass, all inside the current tick. */
public final class StashService {
    public static final int STACK = 0;
    public static final int RESTOCK = 1;
    private static final int OFFHAND = 40;

    private StashService() {}

    /** Item types each player moved with their last quick stack, so Restock (FILL) can bring them back. */
    private static final Map<UUID, Set<Kind>> STASHED = new HashMap<>();

    /** Drops the memory of a player who left. */
    public static void forget(UUID player) {
        STASHED.remove(player);
    }

    public static StashResult run(ServerPlayer player, int mode, long lockedMask, String itemId) {
        StashConfig cfg = StashConfig.get();
        List<NearbyContainers.Found> sources = NearbyContainers.find(player, cfg.range, cfg.containerTypes);
        BackpackBridge.restoreHand(player); // a tool on loan from a backpack goes back before anything moves
        Inventory inv = player.getInventory();

        Predicate<ItemStack> allowed = s -> {
            String id = BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
            return (itemId.isEmpty() || itemId.equals(id)) && !cfg.blacklist.contains(id) && !SpecialItems.isBackpack(s);
        };
        int moved = 0;
        Set<BlockPos> touchedSet = new LinkedHashSet<>();
        if (mode == STACK) {
            IntPredicate stackSlots = i -> i < 36
                    && (cfg.stackHotbar || !Inventory.isHotbarSlot(i))
                    && (lockedMask & (1L << i)) == 0;
            Set<Kind> movedTypes = new HashSet<>();
            for (NearbyContainers.Found src : sources) {
                // shulkers first: items that a container shulker already holds stay inside shulkers
                int n = 0;
                if (cfg.shulkerExtract)
                    n += ShulkerOps.pass(inv, stackSlots, src.container(), allowed, cfg.shulkerSkipUniformFull, movedTypes);
                n += StashOps.stack(inv, stackSlots, src.container(), allowed, movedTypes);
                if (n > 0) {
                    moved += n;
                    touchedSet.add(src.pos());
                }
            }
            if (!movedTypes.isEmpty()) STASHED.computeIfAbsent(player.getUUID(), k -> new HashSet<>()).addAll(movedTypes);
        } else {
            moved = restock(player, inv, sources, cfg, allowed, touchedSet, lockedMask);
        }
        if (moved > 0) player.containerMenu.broadcastChanges();
        List<BlockPos> touched = new ArrayList<>(touchedSet);
        if (touched.size() > 64) touched = touched.subList(0, 64);
        return new StashResult(mode, moved, touchedSet.size(), touched, sources.size(), cfg.range);
    }

    /**
     * Pass 1 tops up partial stacks from every container (nearest first). Then, depending on the mode, pass 2 brings
     * new stacks into free slots: FILL only for item types you carry or just stashed, TAKE_ALL for everything.
     */
    private static int restock(ServerPlayer player, Inventory inv, List<NearbyContainers.Found> sources, StashConfig cfg,
                               Predicate<ItemStack> allowed, Set<BlockPos> touched, long lockedMask) {
        IntPredicate topUpSlots = i -> i < 36 || i == OFFHAND;
        int moved = 0;
        for (NearbyContainers.Found src : sources) {
            int n = StashOps.restock(inv, topUpSlots, src.container(), allowed);
            if (n > 0) {
                moved += n;
                touched.add(src.pos());
            }
        }
        if (cfg.restockMode == StashConfig.RestockMode.TOP_UP) return moved;

        Predicate<ItemStack> wanted = allowed;
        if (cfg.restockMode == StashConfig.RestockMode.FILL) {
            Set<Kind> types = new HashSet<>(STASHED.getOrDefault(player.getUUID(), Set.of()));
            for (int i = 0; i < 36; i++) if (!inv.getItem(i).isEmpty()) types.add(Kind.of(inv.getItem(i)));
            if (!inv.getItem(OFFHAND).isEmpty()) types.add(Kind.of(inv.getItem(OFFHAND)));
            wanted = s -> types.contains(Kind.of(s)) && allowed.test(s);
        }
        // a locked slot is reserved: new stacks are never brought into it, even when it is empty
        IntPredicate newSlots = i -> (i >= 9 && i < 36 || (cfg.restockFillHotbar && Inventory.isHotbarSlot(i)))
                && (lockedMask & (1L << i)) == 0;
        for (NearbyContainers.Found src : sources) {
            int n = StashOps.pull(inv, newSlots, src.container(), wanted, cfg.restockKeepFreeSlots);
            if (n > 0) {
                moved += n;
                touched.add(src.pos());
            }
        }
        return moved;
    }
}
