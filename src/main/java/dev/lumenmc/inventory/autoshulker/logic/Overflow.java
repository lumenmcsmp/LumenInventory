package dev.lumenmc.inventory.autoshulker.logic;

import dev.lumenmc.inventory.autoshulker.net.PrefsPayload;
import dev.lumenmc.inventory.autoshulker.server.Notices;
import dev.lumenmc.inventory.autoshulker.server.PlayerPrefs;
import dev.lumenmc.inventory.autoshulker.server.ServerConfig;
import dev.lumenmc.inventory.core.Shulkers;
import dev.lumenmc.inventory.core.backpack.BackpackBridge;
import dev.lumenmc.inventory.core.backpack.BackpackShulkers;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * Glue between the mixins and {@link ShulkerStore}: what to do with a stack that does not fit. Destinations: the shulkers of the
 * inventory, the shulkers inside the worn or carried backpack, and a box taken off a stack of empty shulkers when a slot is free
 * to hold it.
 */
public final class Overflow {
    private Overflow() {}

    public static boolean active(ServerPlayer p) {
        return !p.isSpectator() && ServerConfig.get().activeIn(p.level().dimension().identifier().toString());
    }

    /**
     * Stores {@code stack} into shulkers. Returns the count moved; {@code stack} shrinks. With the player's "skip locked
     * shulkers" switch on, shulkers (and stacks of them) in locked slots are left alone.
     */
    public static int toShulkers(ServerPlayer p, ItemStack stack) {
        if (!ShulkerStore.storable(stack)) return 0;
        PrefsPayload prefs = PlayerPrefs.of(p);
        if (!prefs.filter().allows(stack)) return 0;
        ItemStack like = stack.copy();
        List<ShulkerStore.Box> boxes = boxes(p, prefs);
        int moved = boxes.isEmpty() ? 0 : ShulkerStore.storeInto(boxes, stack);
        if (!stack.isEmpty()) moved += intoPeeled(p, prefs, stack);
        done(p, like, moved);
        return moved;
    }

    /**
     * The incoming stack is about to take the LAST empty slot and no shulker has room for it: with a stack of empty shulkers at
     * hand, that slot gets one of those boxes instead, and the items go inside it. Returns the count moved.
     */
    public static int beforeLastSlot(ServerPlayer p, ItemStack stack) {
        if (!ServerConfig.get().peelStacks || !ShulkerStore.storable(stack)) return 0;
        PrefsPayload prefs = PlayerPrefs.of(p);
        if (!prefs.filter().allows(stack)) return 0;
        Inventory inv = p.getInventory();
        int empty = 0;
        for (int i = 0; i < 36; i++) if (inv.getItem(i).isEmpty()) empty++;
        if (empty != 1 || partialRoom(inv, stack) >= stack.getCount() || !hasStack(inv, prefs)) return 0;
        for (ShulkerStore.Box box : boxes(p, prefs)) if (box.hasRoomFor(stack)) return 0;
        ItemStack like = stack.copy();
        int moved = intoPeeled(p, prefs, stack);
        done(p, like, moved);
        return moved;
    }

    private static void done(ServerPlayer p, ItemStack like, int moved) {
        if (moved <= 0) return;
        p.getInventory().setChanged();
        Notices.record(p, like, moved);
    }

    private static List<ShulkerStore.Box> boxes(ServerPlayer p, PrefsPayload prefs) {
        Inventory inv = p.getInventory();
        List<ShulkerStore.Box> boxes = new ArrayList<>();
        for (int i = 0; i < 36; i++) {
            ItemStack s = inv.getItem(i);
            if (ShulkerStore.usable(s) && !locked(prefs, i)) boxes.add(ShulkerStore.boxOf(s));
        }
        // Shulkers inside the worn or carried backpack (optional mod): after the inventory ones unless backpackFirst.
        if (ServerConfig.get().useBackpackShulkers) {
            BackpackShulkers bag = BackpackBridge.shulkers(p);
            if (bag != null) {
                bag.begin();
                List<ShulkerStore.Box> inside = bag.handles().stream().map(ShulkerStore::boxOf).toList();
                boxes.addAll(ServerConfig.get().backpackFirst ? 0 : boxes.size(), inside);
            }
        }
        return boxes;
    }

    private static boolean locked(PrefsPayload prefs, int slot) {
        return prefs.skipLockedBoxes() && (prefs.lockMask() & (1L << slot)) != 0;
    }

    private static boolean hasStack(Inventory inv, PrefsPayload prefs) {
        for (int i = 9; i < 36; i++) if (Shulkers.isStackedEmpty(inv.getItem(i)) && !locked(prefs, i)) return true;
        return false;
    }

    /** Takes one box off a stack of empty shulkers into a free main-inventory slot and stores into it. */
    private static int intoPeeled(ServerPlayer p, PrefsPayload prefs, ItemStack stack) {
        if (!ServerConfig.get().peelStacks) return 0;
        Inventory inv = p.getInventory();
        IntPredicate stacks = i -> !locked(prefs, i);
        // a locked empty slot is reserved: never put the new box there
        IntPredicate free = i -> (prefs.lockMask() & (1L << i)) == 0;
        Shulkers.Peeled peeled = Shulkers.peel(inv, stacks, free);
        return peeled == null ? 0 : ShulkerStore.insert(inv.getItem(peeled.to()), stack);
    }

    private static int partialRoom(Inventory inv, ItemStack stack) {
        int room = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (i >= 36 && i != Inventory.SLOT_OFFHAND) continue;
            ItemStack s = inv.getItem(i);
            if (!s.isEmpty() && s.isStackable() && ItemStack.isSameItemSameComponents(s, stack)) room += Math.max(0, s.getMaxStackSize() - s.getCount());
        }
        return room;
    }

    /** No free slot and no partial stack of this item: vanilla cannot take it. */
    public static boolean full(Inventory inv, ItemStack stack) {
        return inv.getFreeSlot() == -1 && inv.getSlotWithRemainingSpace(stack) == -1;
    }
}
