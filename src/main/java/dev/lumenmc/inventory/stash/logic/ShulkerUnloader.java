package dev.lumenmc.inventory.stash.logic;

import net.minecraft.core.NonNullList;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

import java.util.function.IntPredicate;
import java.util.function.Predicate;

/** The "unload" button: empties up to {@link #MAX_SHULKERS} full shulker boxes of the inventory into an open container. */
public final class ShulkerUnloader {
    public static final int MAX_SHULKERS = 2;

    public enum Status { OK, NO_SHULKERS, CHEST_FULL }

    public record Result(Status status, int moved, int shulkers) {}

    private ShulkerUnloader() {}

    /**
     * What does not fit stays in its shulker, so nothing is lost or duplicated.
     *
     * @param invSlots inventory slots that may be touched (locked slots are excluded by the caller)
     */
    public static Result unload(Container inv, IntPredicate invSlots, Container chest, Predicate<ItemStack> allowed) {
        int moved = 0, used = 0;
        boolean leftover = false;
        for (int slot = 0; slot < inv.getContainerSize() && used < MAX_SHULKERS; slot++) {
            if (!invSlots.test(slot)) continue;
            ItemStack shulker = inv.getItem(slot);
            if (!dev.lumenmc.inventory.core.Shulkers.usable(shulker)) continue;
            NonNullList<ItemStack> items = ShulkerOps.read(shulker);
            if (!isFull(items)) continue;
            used++;
            boolean changed = false;
            for (int i = 0; i < items.size(); i++) {
                ItemStack s = items.get(i);
                if (s.isEmpty()) continue;
                if (!allowed.test(s)) { leftover = true; continue; }
                int before = s.getCount();
                ItemStack rest = insert(chest, s.copy());
                moved += before - rest.getCount();
                if (rest.getCount() != before) {
                    items.set(i, rest.isEmpty() ? ItemStack.EMPTY : rest);
                    changed = true;
                }
                if (!rest.isEmpty()) leftover = true;
            }
            if (changed) dev.lumenmc.inventory.core.Shulkers.write(shulker, items);
        }
        if (moved > 0) {
            chest.setChanged();
            inv.setChanged();
        }
        Status st = used == 0 ? Status.NO_SHULKERS : (moved == 0 && leftover ? Status.CHEST_FULL : Status.OK);
        return new Result(st, moved, used);
    }

    private static boolean isFull(NonNullList<ItemStack> items) {
        for (ItemStack s : items) {
            if (s.isEmpty() || s.getCount() < s.getMaxStackSize()) return false;
        }
        return true;
    }

    /** Fills partial stacks first, then empty slots. Returns what did not fit. */
    private static ItemStack insert(Container chest, ItemStack stack) {
        int n = chest.getContainerSize();
        for (int i = 0; i < n && !stack.isEmpty(); i++) {
            ItemStack c = chest.getItem(i);
            if (c.isEmpty() || !ItemStack.isSameItemSameComponents(c, stack)) continue;
            int move = Math.min(c.getMaxStackSize() - c.getCount(), stack.getCount());
            if (move > 0) {
                c.grow(move);
                stack.shrink(move);
            }
        }
        for (int i = 0; i < n && !stack.isEmpty(); i++) {
            if (!chest.getItem(i).isEmpty() || !chest.canPlaceItem(i, stack)) continue;
            int move = Math.min(stack.getMaxStackSize(), stack.getCount());
            chest.setItem(i, stack.copyWithCount(move));
            stack.shrink(move);
        }
        return stack;
    }
}
