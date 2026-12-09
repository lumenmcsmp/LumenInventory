package dev.lumenmc.inventory.core;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * What counts as "the same item type" when a module goes by type rather than by exact components. LumenBackpacks and LumenMirror
 * make their items out of vanilla ones (a backpack is a chest, a mirror an echo shard...); those are types of their own, never
 * mixed up with the base item.
 */
public record Kind(Item item, String mark) {
    public static Kind of(ItemStack stack) {
        return new Kind(stack.getItem(), SpecialItems.mark(stack));
    }
}
