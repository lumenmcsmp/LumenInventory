package dev.lumenmc.inventory.stash;

import dev.lumenmc.inventory.stash.logic.ShulkerUnloader;
import net.minecraft.SharedConstants;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ShulkerUnloaderTest {
    @BeforeAll
    static void boot() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        DataComponentMap plain = DataComponentMap.builder().set(DataComponents.MAX_STACK_SIZE, 64).build();
        BuiltInRegistries.ITEM.listElements().forEach(h -> {
            if (!h.areComponentsBound()) h.bindComponents(plain);
        });
    }

    private static ItemStack shulker(int stacks) {
        NonNullList<ItemStack> items = NonNullList.withSize(27, ItemStack.EMPTY);
        for (int i = 0; i < stacks; i++) items.set(i, new ItemStack(Items.STONE, 64));
        ItemStack s = new ItemStack(Items.SHULKER_BOX);
        s.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
        return s;
    }

    private static int count(ItemStack shulker) {
        NonNullList<ItemStack> items = NonNullList.withSize(27, ItemStack.EMPTY);
        shulker.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(items);
        return items.stream().mapToInt(ItemStack::getCount).sum();
    }

    private static int count(Container c) {
        int n = 0;
        for (int i = 0; i < c.getContainerSize(); i++) n += c.getItem(i).getCount();
        return n;
    }

    @Test
    void twoFullShulkersGoIntoChestAndThirdIsUntouched() {
        SimpleContainer inv = new SimpleContainer(36), chest = new SimpleContainer(54);
        inv.setItem(9, shulker(27));
        inv.setItem(10, shulker(27));
        inv.setItem(11, shulker(27));
        var r = ShulkerUnloader.unload(inv, i -> true, chest, s -> true);
        assertEquals(ShulkerUnloader.Status.OK, r.status());
        assertEquals(2, r.shulkers());
        assertEquals(27 * 64 * 2, r.moved());
        assertEquals(27 * 64 * 2, count(chest));
        assertEquals(0, count(inv.getItem(9)));
        assertEquals(0, count(inv.getItem(10)));
        assertEquals(27 * 64, count(inv.getItem(11)));
    }

    @Test
    void partialShulkersAreIgnored() {
        SimpleContainer inv = new SimpleContainer(36), chest = new SimpleContainer(54);
        inv.setItem(9, shulker(26));
        var r = ShulkerUnloader.unload(inv, i -> true, chest, s -> true);
        assertEquals(ShulkerUnloader.Status.NO_SHULKERS, r.status());
        assertEquals(0, count(chest));
    }

    @Test
    void remainderStaysInShulkerWhenChestIsFull() {
        SimpleContainer inv = new SimpleContainer(36), chest = new SimpleContainer(27);
        for (int i = 0; i < 20; i++) chest.setItem(i, new ItemStack(Items.DIRT, 64));
        inv.setItem(9, shulker(27));
        inv.setItem(10, shulker(27));
        int before = count(chest) + count(inv.getItem(9)) + count(inv.getItem(10));
        var r = ShulkerUnloader.unload(inv, i -> true, chest, s -> true);
        assertEquals(ShulkerUnloader.Status.OK, r.status());
        assertEquals(7 * 64, r.moved());
        assertEquals(before, count(chest) + count(inv.getItem(9)) + count(inv.getItem(10)));
    }

    @Test
    void fullChestReportsChestFull() {
        SimpleContainer inv = new SimpleContainer(36), chest = new SimpleContainer(27);
        for (int i = 0; i < 27; i++) chest.setItem(i, new ItemStack(Items.DIRT, 64));
        inv.setItem(9, shulker(27));
        var r = ShulkerUnloader.unload(inv, i -> true, chest, s -> true);
        assertEquals(ShulkerUnloader.Status.CHEST_FULL, r.status());
        assertEquals(27 * 64, count(inv.getItem(9)));
    }
}
