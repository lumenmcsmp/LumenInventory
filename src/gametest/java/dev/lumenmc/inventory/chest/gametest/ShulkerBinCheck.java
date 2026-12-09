package dev.lumenmc.inventory.chest.gametest;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

/** Small helpers for the server test's shulker assertions. */
final class ShulkerBinCheck {
    private ShulkerBinCheck() {}

    static boolean isNamed(ItemStack s, String name) {
        var n = s.get(DataComponents.CUSTOM_NAME);
        return n != null && name.equals(n.getString());
    }

    static long count(ItemStack box, Item item) {
        ItemContainerContents c = box.get(DataComponents.CONTAINER);
        if (c == null) return 0;
        return c.nonEmptyItemCopyStream().filter(x -> x.is(item)).mapToLong(ItemStack::getCount).sum();
    }
}
