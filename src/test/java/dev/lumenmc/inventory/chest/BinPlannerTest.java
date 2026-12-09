package dev.lumenmc.inventory.chest;

import dev.lumenmc.inventory.chest.group.GroupMode;
import dev.lumenmc.inventory.chest.job.BinPlanner;
import dev.lumenmc.inventory.chest.job.ShulkerBin;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BinPlannerTest {
    @BeforeAll
    static void boot() {
        McBoot.boot();
    }

    private static ShulkerBin bin(int slot, GroupMode mode) {
        return new ShulkerBin(slot, new ItemStack(Items.SHULKER_BOX), mode);
    }

    @Test
    void perItemSeparatesAndConserves() {
        List<ShulkerBin> bins = List.of(bin(0, GroupMode.PER_ITEM), bin(1, GroupMode.PER_ITEM), bin(2, GroupMode.PER_ITEM));
        BinPlanner p = new BinPlanner(bins, GroupMode.PER_ITEM, false);
        assertTrue(p.place(new ItemStack(Items.STONE, 64)).isEmpty());
        assertTrue(p.place(new ItemStack(Items.DIRT, 64)).isEmpty());
        assertTrue(p.place(new ItemStack(Items.STONE, 64)).isEmpty());
        // stone shulker is shared, dirt is in another one
        assertTrue(bins.get(0).accepts("minecraft:stone"));
        assertFalse(bins.get(0).accepts("minecraft:dirt"));
        assertTrue(bins.get(1).accepts("minecraft:dirt"));
        assertTrue(bins.get(2).isEmptyBin());
    }

    @Test
    void fullShulkerOverflowsToNext() {
        List<ShulkerBin> bins = List.of(bin(0, GroupMode.PER_ITEM), bin(1, GroupMode.PER_ITEM));
        BinPlanner p = new BinPlanner(bins, GroupMode.PER_ITEM, false);
        int leftover = 0;
        for (int i = 0; i < 30; i++) leftover += p.place(new ItemStack(Items.STONE, 64)).getCount();
        assertEquals(0, leftover);
        assertTrue(bins.get(0).isFull());
        assertFalse(bins.get(1).isEmptyBin());
    }

    @Test
    void noRoomReturnsRemainderWithoutMixing() {
        List<ShulkerBin> bins = List.of(bin(0, GroupMode.PER_ITEM));
        BinPlanner p = new BinPlanner(bins, GroupMode.PER_ITEM, false);
        p.place(new ItemStack(Items.STONE, 64));
        assertEquals(64, p.place(new ItemStack(Items.DIRT, 64)).getCount());
        // with mix overflow it fits
        BinPlanner mix = new BinPlanner(bins, GroupMode.PER_ITEM, true);
        assertTrue(mix.place(new ItemStack(Items.DIRT, 64)).isEmpty());
    }

    @Test
    void mixedFillsCompactly() {
        List<ShulkerBin> bins = List.of(bin(0, GroupMode.MIXED), bin(1, GroupMode.MIXED));
        BinPlanner p = new BinPlanner(bins, GroupMode.MIXED, false);
        p.place(new ItemStack(Items.STONE, 10));
        p.place(new ItemStack(Items.DIRT, 10));
        assertFalse(bins.get(0).isEmptyBin());
        assertTrue(bins.get(1).isEmptyBin());
    }

    @Test
    void partialStacksMerge() {
        ShulkerBin b = bin(0, GroupMode.PER_ITEM);
        b.insert(new ItemStack(Items.STONE, 30));
        b.insert(new ItemStack(Items.STONE, 30));
        assertTrue(b.insert(new ItemStack(Items.STONE, 4)).isEmpty());
        assertFalse(b.isFull());
    }

    @Test
    void touchedAndDistinctItemsAreTracked() {
        net.minecraft.world.SimpleContainer inv = new net.minecraft.world.SimpleContainer(1);
        inv.setItem(0, new ItemStack(Items.SHULKER_BOX));
        ShulkerBin b = new ShulkerBin(0, inv.getItem(0), GroupMode.MIXED);
        assertFalse(b.isTouched());
        assertEquals(0, b.distinctItems());
        b.insert(new ItemStack(Items.STONE, 5));
        b.insert(new ItemStack(Items.DIRT, 5));
        assertTrue(b.isTouched());
        assertEquals(2, b.distinctItems());
        b.writeBack(inv, x -> fail("nothing should overflow"));
        assertTrue(b.isTouched()); // stays set after the write-back so the toast can count it
    }

    @Test
    void expanderSuppliesBinsWhenNoneLeft() {
        List<ShulkerBin> bins = new java.util.ArrayList<>();
        int[] spare = {2};
        BinPlanner p = new BinPlanner(bins, GroupMode.PER_ITEM, false);
        p.setExpander(() -> {
            if (spare[0]-- <= 0) return null;
            ShulkerBin b = bin(bins.size(), GroupMode.PER_ITEM);
            bins.add(b);
            return b;
        });
        int leftover = 0;
        for (int i = 0; i < 60; i++) leftover += p.place(new ItemStack(Items.STONE, 64)).getCount();
        assertEquals(6 * 64, leftover); // two shulkers = 54 stacks, the rest stays behind
        assertEquals(2, bins.size());
    }

    @Test
    void stackedEmptyShulkersAreRecognised() {
        assertTrue(ShulkerBin.isStackedEmpty(new ItemStack(Items.SHULKER_BOX, 5)));
        assertFalse(ShulkerBin.isStackedEmpty(new ItemStack(Items.SHULKER_BOX, 1)));
        assertFalse(ShulkerBin.isStackedEmpty(new ItemStack(Items.STONE, 5)));
    }
}
