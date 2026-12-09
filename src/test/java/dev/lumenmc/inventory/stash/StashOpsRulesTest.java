package dev.lumenmc.inventory.stash;

import dev.lumenmc.inventory.stash.logic.StashOps;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Slot rules of sided containers (an admin can add them to containerTypes): never take or put where vanilla does not allow. */
class StashOpsRulesTest {
    @BeforeAll
    static void boot() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        DataComponentMap plain = DataComponentMap.builder().set(DataComponents.MAX_STACK_SIZE, 64).build();
        BuiltInRegistries.ITEM.listElements().forEach(h -> {
            if (!h.areComponentsBound()) h.bindComponents(plain);
        });
    }

    private static FurnaceBlockEntity furnace() {
        return new FurnaceBlockEntity(BlockPos.ZERO, Blocks.FURNACE.defaultBlockState());
    }

    private static int total(net.minecraft.world.Container c) {
        int n = 0;
        for (int i = 0; i < c.getContainerSize(); i++) n += c.getItem(i).getCount();
        return n;
    }

    @Test
    void restockNeverTakesFromFurnaceInputSlot() {
        FurnaceBlockEntity f = furnace();
        f.setItem(0, new ItemStack(Items.IRON_ORE, 10)); // being smelted: a hopper cannot take it
        SimpleContainer inv = new SimpleContainer(36);
        inv.setItem(0, new ItemStack(Items.IRON_ORE, 1));
        int moved = StashOps.restock(inv, i -> true, f, s -> true);
        assertEquals(0, moved);
        assertEquals(10, f.getItem(0).getCount());
        assertEquals(0, StashOps.pull(inv, i -> true, f, s -> true, 0));
        assertEquals(10, f.getItem(0).getCount());
    }

    @Test
    void pullTakesFurnaceOutputLikeAHopperAndConservesItems() {
        FurnaceBlockEntity f = furnace();
        f.setItem(2, new ItemStack(Items.IRON_INGOT, 10));
        SimpleContainer inv = new SimpleContainer(36);
        assertEquals(10, StashOps.pull(inv, i -> true, f, s -> true, 0));
        assertEquals(10, total(inv));
        assertEquals(0, total(f));
    }

    @Test
    void quickStackNeverFillsFurnaceOutputSlot() {
        FurnaceBlockEntity f = furnace();
        f.setItem(2, new ItemStack(Items.IRON_INGOT, 10));
        SimpleContainer inv = new SimpleContainer(36);
        inv.setItem(0, new ItemStack(Items.IRON_INGOT, 5));
        StashOps.stack(inv, i -> true, f, s -> true);
        // output slot untouched; ingots may only enter the input slot (the top face), never the result slot
        assertEquals(10, f.getItem(2).getCount());
        assertEquals(15, total(inv) + total(f));
    }
}
