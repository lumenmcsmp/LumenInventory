package dev.lumenmc.inventory.stash.logic;

import dev.lumenmc.inventory.core.Kind;
import dev.lumenmc.inventory.core.Shulkers;
import net.minecraft.core.NonNullList;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

import java.util.Set;
import java.util.function.IntPredicate;
import java.util.function.Predicate;

/**
 * Shulker-aware step of the quick stack. It reads the vanilla container component, which is also what
 * EasyShulkerBoxes / Item Interactions store, so it needs no extra dependency.
 * <ul>
 *   <li>Extract: what the player's shulkers hold goes to the container when it already has that item loose.
 *       What does not fit stays in the shulker.</li>
 *   <li>Insert: the player's loose items go into a container shulker that already holds them.</li>
 * </ul>
 */
public final class ShulkerOps {
    private ShulkerOps() {}

    public static boolean isShulker(ItemStack s) {
        return Shulkers.isShulker(s);
    }

    public static NonNullList<ItemStack> read(ItemStack box) {
        return Shulkers.read(box);
    }

    private static boolean eligible(ItemStack st, boolean skipUniform) {
        return isShulker(st) && !(skipUniform && Shulkers.isUniformFull(st));
    }

    /** A loose (not shulker-held) stack of the same item and components. */
    private static boolean hasLoose(Container c, ItemStack st) {
        for (int i = 0; i < c.getContainerSize(); i++) {
            ItemStack t = c.getItem(i);
            if (!t.isEmpty() && !isShulker(t) && ItemStack.isSameItemSameComponents(t, st)) return true;
        }
        return false;
    }

    /**
     * Fills the container's shulkers with the player's loose items that they already hold. Shulkers are never emptied.
     *
     * @param invSlots player slots that may be touched (hotbar rule and locks already applied)
     * @return number of items moved; item types that moved are added to {@code movedTypes}
     */
    public static int pass(Container inv, IntPredicate invSlots, Container target, Predicate<ItemStack> allowed,
                           boolean skipUniform, Set<Kind> movedTypes) {
        int moved = 0;
        // insert: loose player items into container shulkers that already hold them
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (!invSlots.test(i)) continue;
            ItemStack st = inv.getItem(i);
            if (st.isEmpty() || !st.getItem().canFitInsideContainerItems() || !allowed.test(st)) continue;
            ItemStack rest = st.copy();
            for (int j = 0; j < target.getContainerSize() && !rest.isEmpty(); j++) {
                ItemStack box = target.getItem(j);
                if (!eligible(box, skipUniform)) continue;
                NonNullList<ItemStack> inner = read(box);
                if (inner.stream().noneMatch(s -> ItemStack.isSameItemSameComponents(s, rest))) continue;
                int before = rest.getCount();
                insert(inner, rest);
                if (rest.getCount() != before) {
                    Shulkers.write(box, inner);
                    target.setChanged();
                }
            }
            int done = st.getCount() - rest.getCount();
            if (done > 0) {
                inv.setItem(i, rest.isEmpty() ? ItemStack.EMPTY : rest);
                moved += done;
                if (movedTypes != null) movedTypes.add(Kind.of(st));
            }
        }
        if (moved > 0) {
            inv.setChanged();
            target.setChanged();
        }
        return moved;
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
