package dev.lumenmc.inventory.core.source;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;

/**
 * A place items can be taken from. Server side and short lived: get the sources, plan and take in the same tick, drop them.
 * Nothing is created or destroyed: what {@link #extract} returns is exactly what left.
 */
public interface ItemSource {
    /** Declared in the order a player would expect things to be taken. */
    enum Type { INVENTORY, INVENTORY_SHULKER, BACKPACK, BACKPACK_SHULKER, CONTAINER }

    Type type();

    int size();

    /** The live stack, for reading only: changes go through {@link #extract}. */
    ItemStack get(int slot);

    /** Removes up to {@code count} items of that slot and saves. EMPTY when nothing may be taken. */
    ItemStack extract(int slot, int count);

    /** Block position of a world container, null otherwise. */
    default BlockPos pos() {
        return null;
    }

    /** After a live stack of this source was edited in place (the contents of a shulker box): saves it. */
    default void save() {}

    /** The backpack a backpack source belongs to, EMPTY for every other source. */
    default ItemStack owner() {
        return ItemStack.EMPTY;
    }

    /** Takes up to {@code max} items matching the filter. */
    default List<ItemStack> take(Predicate<ItemStack> match, int max) {
        List<ItemStack> out = new ArrayList<>();
        int left = max;
        for (int i = 0; i < size() && left > 0; i++) {
            ItemStack in = get(i);
            if (in.isEmpty() || !match.test(in)) continue;
            ItemStack got = extract(i, left);
            if (got.isEmpty()) continue;
            left -= got.getCount();
            out.add(got);
        }
        return out;
    }
}
