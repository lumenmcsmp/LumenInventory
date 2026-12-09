package dev.lumenmc.inventory.stash.logic;

import dev.lumenmc.inventory.core.Shulkers;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;


/**
 * Shulker box contents for the quick stack and the unload button. It reads the vanilla container component, which is also what
 * EasyShulkerBoxes / Item Interactions store, so it needs no extra dependency.
 */
public final class ShulkerOps {
    private ShulkerOps() {}

    public static boolean isShulker(ItemStack s) {
        return Shulkers.isShulker(s);
    }

    public static NonNullList<ItemStack> read(ItemStack box) {
        return Shulkers.read(box);
    }

    /** Partial stacks first, then empty slots; whatever does not fit stays in {@code rest}. */
    static void insert(NonNullList<ItemStack> inner, ItemStack rest) {
        for (ItemStack t : inner) {
            if (rest.isEmpty()) return;
            if (t.isEmpty() || !ItemStack.isSameItemSameComponents(t, rest)) continue;
            int n = Math.min(t.getMaxStackSize() - t.getCount(), rest.getCount());
            if (n <= 0) continue;
            t.grow(n);
            rest.shrink(n);
        }
        for (int i = 0; i < inner.size() && !rest.isEmpty(); i++) {
            if (!inner.get(i).isEmpty()) continue;
            int n = Math.min(rest.getCount(), rest.getMaxStackSize());
            inner.set(i, rest.copyWithCount(n));
            rest.shrink(n);
        }
    }
}
