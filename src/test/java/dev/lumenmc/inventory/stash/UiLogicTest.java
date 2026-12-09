package dev.lumenmc.inventory.stash;

import dev.lumenmc.inventory.stash.client.gui.LockGrid;
import org.junit.jupiter.api.Test;

import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.*;

class UiLogicTest {
    @Test
    void gridMapsToInventorySlots() {
        assertEquals(9, LockGrid.slotAt(0, 0));
        assertEquals(35, LockGrid.slotAt(8, 2));
        assertEquals(0, LockGrid.slotAt(0, 3));
        assertEquals(8, LockGrid.slotAt(8, 3));
        assertEquals(-1, LockGrid.slotAt(9, 0));
        assertEquals(-1, LockGrid.slotAt(0, 4));
    }

    @Test
    void everyGridCellIsALockableSlotAndAllAreDistinct() {
        var seen = new TreeSet<Integer>();
        for (int r = 0; r < LockGrid.ROWS; r++) {
            for (int c = 0; c < LockGrid.COLUMNS; c++) {
                int slot = LockGrid.slotAt(c, r);
                assertTrue(LockGrid.lockable(slot));
                assertTrue(seen.add(slot), "duplicate slot " + slot);
            }
        }
        assertEquals(36, seen.size());
    }

    @Test
    void armorSlotsCannotBeLocked() {
        var locked = new TreeSet<Integer>();
        for (int slot : new int[]{36, 37, 38, 39, 41, -1}) assertFalse(LockGrid.toggle(locked, slot));
        assertTrue(locked.isEmpty());
    }

    @Test
    void toggleAndMaskIncludeOffhand() {
        var locked = new TreeSet<Integer>();
        assertTrue(LockGrid.toggle(locked, 3));
        assertTrue(LockGrid.toggle(locked, LockGrid.OFFHAND));
        assertEquals((1L << 3) | (1L << 40), LockGrid.mask(locked));
        assertTrue(LockGrid.toggle(locked, 3));
        assertEquals(1L << 40, LockGrid.mask(locked));
    }
}
