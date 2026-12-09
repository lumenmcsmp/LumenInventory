package dev.lumenmc.inventory.chest.job;

import dev.lumenmc.inventory.core.SpecialItems;
import dev.lumenmc.inventory.chest.group.GroupMode;
import dev.lumenmc.inventory.chest.group.Grouper;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Decides which shulker a stack goes into. Pure logic over bins, no world access. */
public final class BinPlanner {
    private final List<ShulkerBin> bins;
    private final GroupMode mode;
    private final boolean mixOverflow;
    private java.util.function.Supplier<ShulkerBin> expander;

    public BinPlanner(List<ShulkerBin> bins, GroupMode mode, boolean mixOverflow) {
        this.bins = bins;
        this.mode = mode;
        this.mixOverflow = mixOverflow;
    }

    /** Hands out one more empty shulker (peeled off a Carpet stack) when the current bins ran out; null if none. */
    public void setExpander(java.util.function.Supplier<ShulkerBin> expander) {
        this.expander = expander;
    }

    /** Places the stack; returns the remainder that did not fit anywhere. */
    public ItemStack place(ItemStack stack) {
        if (SpecialItems.carriesBackpack(stack)) return stack; // before any shulker is peeled for it
        String key = Grouper.key(stack, mode);
        ItemStack rest = stack;
        // 1) bins already dedicated to this group (non-empty first -> compact)
        for (ShulkerBin b : bins) {
            if (rest.isEmpty()) return rest;
            if (!b.isEmptyBin() && b.accepts(key) && b.hasRoomFor(rest)) rest = b.insert(rest);
        }
        // 2) empty bins
        boolean backedRefused = false;
        for (ShulkerBin b : bins) {
            if (rest.isEmpty()) return rest;
            if (!b.isEmptyBin()) continue;
            // Empty boxes inside a backpack are all alike: if the backpack refused this stack for one (size cap), it refuses it for
            // the rest too, and asking each costs a measurement of the whole backpack.
            if (b.isBacked() && backedRefused) continue;
            int before = rest.getCount();
            rest = b.insert(rest);
            if (b.isBacked() && rest.getCount() == before) backedRefused = true;
        }
        // 2b) peel fresh shulkers off stacked ones while the inventory has room for them
        while (!rest.isEmpty() && expander != null) {
            ShulkerBin fresh = expander.get();
            if (fresh == null) break;
            rest = fresh.insert(rest);
        }
        // 3) optionally spill into any bin with room
        if (mixOverflow) {
            for (ShulkerBin b : bins) {
                if (rest.isEmpty()) return rest;
                if (b.hasRoomFor(rest)) rest = b.insert(rest);
            }
        }
        return rest;
    }
}
