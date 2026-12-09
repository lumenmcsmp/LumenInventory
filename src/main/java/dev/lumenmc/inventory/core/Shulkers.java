package dev.lumenmc.inventory.core;

import java.util.function.IntPredicate;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.Container;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.ShulkerBoxBlock;

/**
 * Shulker box items, one place for every module. Contents live in the vanilla {@code DataComponents.CONTAINER}, which is also
 * what Easy Shulker Boxes / Item Interactions store. Stacks of several boxes (LumenStackableShulkers, Carpet) are never read or
 * written as containers: the only thing done with them is {@link #peel peeling} one empty box off.
 */
public final class Shulkers {
    public static final int SLOTS = 27;

    private Shulkers() {}

    /** Any stack of shulker boxes, whatever its count. */
    public static boolean isShulkerItem(ItemStack s) {
        return !s.isEmpty() && s.getItem() instanceof BlockItem bi && bi.getBlock() instanceof ShulkerBoxBlock;
    }

    /** A single shulker box item. */
    public static boolean isShulker(ItemStack s) {
        return s.getCount() == 1 && isShulkerItem(s);
    }

    /**
     * A box that may be rewritten: a single one that is not an unopened loot container (its loot would be rolled into the remaining
     * free slots and the overflow lost) and whose contents fit 27 slots (rewriting a longer list would drop items).
     */
    public static boolean usable(ItemStack s) {
        return isShulker(s) && !s.has(DataComponents.CONTAINER_LOOT)
                && s.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).size() <= SLOTS;
    }

    /** A stack of several empty shulker boxes. */
    public static boolean isStackedEmpty(ItemStack s) {
        return s.getCount() > 1 && isShulkerItem(s) && !s.has(DataComponents.CONTAINER_LOOT)
                && !s.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItems().iterator().hasNext();
    }

    /** Always read from the live stack: another mod may have changed it since the last look. */
    public static NonNullList<ItemStack> read(ItemStack box) {
        NonNullList<ItemStack> items = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
        box.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(items);
        return items;
    }

    public static void write(ItemStack box, NonNullList<ItemStack> items) {
        box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
    }

    /** Bulk storage: every slot holds a full stack of the same item (same components). Usually meant to stay as is. */
    public static boolean isUniformFull(ItemStack box) {
        NonNullList<ItemStack> items = read(box);
        ItemStack first = items.get(0);
        if (first.isEmpty()) return false;
        for (ItemStack s : items) {
            if (s.isEmpty() || !ItemStack.isSameItemSameComponents(s, first) || s.getCount() < s.getMaxStackSize()) return false;
        }
        return true;
    }

    /** Where {@link #peel} took from and put to. */
    public record Peeled(int from, int to) {}

    /**
     * Moves exactly one box from the first stack of empty shulkers in an allowed slot into the first empty allowed slot. Nothing
     * happens (null) without both. Only the main inventory (9..35) is ever used, whatever the predicates say.
     */
    public static Peeled peel(Container inv, IntPredicate from, IntPredicate to) {
        for (int i = 9; i < 36; i++) {
            ItemStack stack = inv.getItem(i);
            if (!from.test(i) || !isStackedEmpty(stack)) continue;
            for (int j = 9; j < 36; j++) {
                if (!to.test(j) || !inv.getItem(j).isEmpty()) continue;
                inv.setItem(j, stack.copyWithCount(1));
                stack.shrink(1);
                inv.setChanged();
                return new Peeled(i, j);
            }
            return null;
        }
        return null;
    }
}
