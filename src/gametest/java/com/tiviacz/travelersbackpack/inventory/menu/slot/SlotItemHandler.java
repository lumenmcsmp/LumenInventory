package com.tiviacz.travelersbackpack.inventory.menu.slot;

import net.minecraft.world.Container;
import net.minecraft.world.inventory.Slot;

/** TEST DOUBLE: like the real one it hides Slot.index with its own handler index. */
public class SlotItemHandler extends Slot {
    protected final int index;

    public SlotItemHandler(Container c, int index, int x, int y) {
        super(c, index, x, y);
        this.index = index;
    }
}
