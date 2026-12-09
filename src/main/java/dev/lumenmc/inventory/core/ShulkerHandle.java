package dev.lumenmc.inventory.core;

import net.minecraft.world.item.ItemStack;

/**
 * Where a shulker lives when it is not a plain inventory slot (e.g. inside a backpack). It always answers with the LIVE stack,
 * so the real stack wins, exactly like an inventory slot. Implementations must be cheap to call.
 */
public interface ShulkerHandle {
    /** The live shulker stack right now, or EMPTY if it is gone. The same instance until the next refresh. */
    ItemStack current();

    /** Called after the contents of {@link #current()} changed, to persist them (e.g. save the backpack). */
    void saved();

    /**
     * Whether the shulker may become {@code after} (it is about to receive items from outside), e.g. without taking the
     * backpack around it over its size limit. A yes is remembered: later answers count it, written back or not.
     */
    default boolean fits(ItemStack after) {
        return true;
    }
}
