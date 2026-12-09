package dev.lumenmc.inventory.chest.job;

import dev.lumenmc.inventory.chest.group.GroupMode;
import dev.lumenmc.inventory.core.Shulkers;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Takes empty shulker boxes out of stacks, one at a time, into free slots. Only the main inventory is used
 * (slots 9..35): never the hotbar, armor or offhand. Each peel moves exactly one item from the stack to the free slot,
 * so shulkers are neither lost nor created.
 */
public final class StackPeeler {
    public static final int FIRST_SLOT = 9;
    public static final int END_SLOT = 36;

    private final Container inv;
    private final List<ShulkerBin> bins;
    private final GroupMode mode;

    public StackPeeler(Container inv, List<ShulkerBin> bins, GroupMode mode) {
        this.inv = inv;
        this.bins = bins;
        this.mode = mode;
    }

    public static boolean inRange(int slot) {
        return slot >= FIRST_SLOT && slot < END_SLOT;
    }

    public boolean hasStacks() {
        for (int i = FIRST_SLOT; i < END_SLOT; i++) {
            if (ShulkerBin.isStackedEmpty(inv.getItem(i))) return true;
        }
        return false;
    }

    /**
     * Peels one shulker into a free slot and returns a bin for it, or null if there is no stack or no free slot. The
     * rest of the stack stays where it is; when only one is left it becomes a normal bin in place.
     */
    public ShulkerBin peel() {
        Shulkers.Peeled p = Shulkers.peel(inv, i -> true, i -> true);
        if (p == null) return null;
        ItemStack stack = inv.getItem(p.from());
        if (stack.getCount() == 1) binAt(p.from()); // last one: usable where it is
        return binAt(p.to());
    }

    /**
     * The bin of an inventory slot, re-read now. One per slot, always: the player may have moved a box out of a slot that this
     * run already knows, and two working copies of the box that lands there would overwrite each other's contents.
     */
    private ShulkerBin binAt(int slot) {
        for (ShulkerBin b : bins) {
            if (b.inventorySlot != slot) continue;
            if (!b.isDirty()) b.refresh(inv);
            return b;
        }
        ShulkerBin b = new ShulkerBin(slot, inv.getItem(slot), mode);
        bins.add(b);
        return b;
    }
}
