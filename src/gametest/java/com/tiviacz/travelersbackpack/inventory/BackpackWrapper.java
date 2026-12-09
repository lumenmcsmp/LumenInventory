package com.tiviacz.travelersbackpack.inventory;

import com.mojang.datafixers.util.Pair;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.ItemStack;

/** TEST DOUBLE with the same name and the two methods LumenTidyUp reads from the real Traveler's Backpack. */
public class BackpackWrapper {
    public List<Integer> unsortables = new ArrayList<>();
    public List<Pair<Integer, Pair<ItemStack, Boolean>>> memory = new ArrayList<>();

    public List<Integer> getUnsortableSlots() { return unsortables; }
    public List<Pair<Integer, Pair<ItemStack, Boolean>>> getMemorySlots() { return memory; }
}
