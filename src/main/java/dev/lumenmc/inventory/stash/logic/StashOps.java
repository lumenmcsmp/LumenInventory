package dev.lumenmc.inventory.stash.logic;

import dev.lumenmc.inventory.core.Kind;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.HopperBlockEntity;

import java.util.HashSet;
import java.util.Set;
import java.util.function.IntPredicate;
import java.util.function.Predicate;

/**
 * Pure container-to-container moves. Merging reuses vanilla {@link HopperBlockEntity#addItem} so stack limits,
 * components and {@code canPlaceItem} rules are exactly the game's.
 */
public final class StashOps {
    private StashOps() {}

    /**
     * Whether vanilla lets something take {@code stack} out of {@code slot}: the container's own {@code canTakeItem} rule and,
     * for sided containers (furnace, brewing stand...), the same rule a hopper below it uses. Plain chests and barrels allow all.
     */
    public static boolean canTake(Container from, int slot, ItemStack stack, Container into) {
        if (!from.canTakeItem(into, slot, stack)) return false;
        if (from instanceof WorldlyContainer w) {
            boolean exposed = false;
            for (int s : w.getSlotsForFace(Direction.DOWN)) if (s == slot) exposed = true;
            return exposed && w.canTakeItemThroughFace(slot, stack, Direction.DOWN);
        }
        return true;
    }

    /** Item types currently present in {@code container}. */
    public static Set<Kind> itemTypes(Container container) {
        Set<Kind> types = new HashSet<>();
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack s = container.getItem(i);
            if (!s.isEmpty()) types.add(Kind.of(s));
        }
        return types;
    }

    /**
     * Terraria "quick stack": moves stacks from {@code source} into {@code target} only for item types that
     * {@code target} already holds.
     *
     * @return number of items moved
     */
    public static int stack(Container source, IntPredicate sourceSlots, Container target, Predicate<ItemStack> allowed) {
        return stack(source, sourceSlots, target, allowed, null);
    }

    /** Same as {@link #stack(Container, IntPredicate, Container, Predicate)}; item types that moved are added to {@code movedTypes}. */
    public static int stack(Container source, IntPredicate sourceSlots, Container target, Predicate<ItemStack> allowed,
                            Set<Kind> movedTypes) {
        Set<Kind> wanted = itemTypes(target);
        if (wanted.isEmpty()) return 0;
        int moved = 0;
        for (int i = 0; i < source.getContainerSize(); i++) {
            if (!sourceSlots.test(i)) continue;
            ItemStack stack = source.getItem(i);
            if (stack.isEmpty() || !wanted.contains(Kind.of(stack)) || !allowed.test(stack)) continue;
            Kind kind = Kind.of(stack); // read before the move empties the stack
            int before = stack.getCount();
            ItemStack rest = HopperBlockEntity.addItem(null, target, stack, null);
            int done = before - rest.getCount();
            moved += done;
            if (done > 0 && movedTypes != null) movedTypes.add(kind);
            source.setItem(i, rest);
        }
        if (moved > 0) {
            source.setChanged();
            target.setChanged();
        }
        return moved;
    }

    /**
     * Brings stacks from {@code from} into {@code dest}, only into slots accepted by {@code destSlots}: first into
     * partial stacks, then into empty slots, always leaving {@code keepFree} accepted slots empty. Unlike
     * {@link HopperBlockEntity#addItem} it never touches armor or other slots the caller did not allow.
     *
     * @return number of items moved
     */
    public static int pull(Container dest, IntPredicate destSlots, Container from, Predicate<ItemStack> wanted, int keepFree) {
        int free = 0;
        for (int i = 0; i < dest.getContainerSize(); i++) if (destSlots.test(i) && dest.getItem(i).isEmpty()) free++;
        int moved = 0;
        for (int j = 0; j < from.getContainerSize(); j++) {
            ItemStack src = from.getItem(j);
            if (src.isEmpty() || !wanted.test(src) || !canTake(from, j, src, dest)) continue;
            for (int i = 0; i < dest.getContainerSize() && !src.isEmpty(); i++) {
                if (!destSlots.test(i)) continue;
                ItemStack d = dest.getItem(i);
                if (d.isEmpty() || d.getCount() >= d.getMaxStackSize() || !ItemStack.isSameItemSameComponents(d, src)) continue;
                int take = Math.min(src.getCount(), d.getMaxStackSize() - d.getCount());
                src.shrink(take);
                d.grow(take);
                moved += take;
            }
            for (int i = 0; i < dest.getContainerSize() && !src.isEmpty() && free > keepFree; i++) {
                if (!destSlots.test(i) || !dest.getItem(i).isEmpty()) continue;
                int take = Math.min(src.getCount(), src.getMaxStackSize());
                dest.setItem(i, src.split(take));
                free--;
                moved += take;
            }
            if (src.isEmpty()) from.setItem(j, ItemStack.EMPTY);
        }
        if (moved > 0) {
            dest.setChanged();
            from.setChanged();
        }
        return moved;
    }

    /**
     * "Restock": tops up non-full stacks in {@code dest} (slots accepted by {@code destSlots}) from {@code from}.
     *
     * @return number of items moved
     */
    public static int restock(Container dest, IntPredicate destSlots, Container from, Predicate<ItemStack> allowed) {
        int moved = 0;
        for (int i = 0; i < dest.getContainerSize(); i++) {
            if (!destSlots.test(i)) continue;
            ItemStack want = dest.getItem(i);
            if (want.isEmpty() || !want.isStackable() || !allowed.test(want)) continue;
            for (int j = 0; j < from.getContainerSize() && want.getCount() < want.getMaxStackSize(); j++) {
                ItemStack src = from.getItem(j);
                if (src.isEmpty() || !ItemStack.isSameItemSameComponents(want, src) || !canTake(from, j, src, dest)) continue;
                int take = Math.min(src.getCount(), want.getMaxStackSize() - want.getCount());
                if (take <= 0) continue;
                src.shrink(take);
                want.grow(take);
                if (src.isEmpty()) from.setItem(j, ItemStack.EMPTY);
                moved += take;
            }
        }
        if (moved > 0) {
            dest.setChanged();
            from.setChanged();
        }
        return moved;
    }
}
