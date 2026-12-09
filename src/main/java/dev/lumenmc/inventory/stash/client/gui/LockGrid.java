package dev.lumenmc.inventory.stash.client.gui;

import java.util.Set;

/**
 * Maps the lock grid shown in the panel (3 inventory rows on top, the hotbar below, plus the offhand) to inventory
 * slot numbers and to the bitmask sent to the server. Pure, unit-tested.
 */
public final class LockGrid {
    public static final int COLUMNS = 9;
    public static final int ROWS = 4;
    public static final int OFFHAND = 40;

    private LockGrid() {
    }

    /** Inventory slot for a grid cell: rows 0-2 are slots 9-35, row 3 is the hotbar (0-8). */
    public static int slotAt(int column, int row) {
        if (column < 0 || column >= COLUMNS || row < 0 || row >= ROWS) return -1;
        return row == ROWS - 1 ? column : 9 + row * COLUMNS + column;
    }

    /** Slots quick stack may skip: main inventory, hotbar and the offhand (not armor). */
    public static boolean lockable(int slot) {
        return (slot >= 0 && slot <= 35) || slot == OFFHAND;
    }

    /** Adds the slot when missing, removes it otherwise. Returns false when the slot cannot be locked. */
    public static boolean toggle(Set<Integer> locked, int slot) {
        if (!lockable(slot)) return false;
        if (!locked.remove(slot)) locked.add(slot);
        return true;
    }

    /** Bit i set = slot i locked. Only slots 0..40 fit, which a long covers. */
    public static long mask(Set<Integer> locked) {
        long mask = 0;
        for (int slot : locked) if (slot >= 0 && slot < 64) mask |= 1L << slot;
        return mask;
    }
}
