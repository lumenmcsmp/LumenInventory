package dev.lumenmc.inventory.core.backpack;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class BackpackSlotsTest {
    // LumenBackpacks layout: 0..53 storage, 54 power, 55 tool
    @Test
    void powerAndToolSlotsAreExcluded() {
        List<Integer> window = List.of(0, 1, 26, 27, 53, 54, 55);
        assertEquals(List.of(0, 1, 26, 27, 53), BackpackSlots.storageOnly(window, i -> i, 54));
    }

    @Test
    void onlyThreeRowsShownStillKeepsStorageOrder() {
        List<Integer> shown = List.of(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 54, 55);
        assertEquals(10, BackpackSlots.storageOnly(shown, i -> i, 54).size());
    }

    @Test
    void boundaries() {
        assertTrue(BackpackSlots.isStorage(0, 54));
        assertTrue(BackpackSlots.isStorage(53, 54));
        assertFalse(BackpackSlots.isStorage(54, 54));
        assertFalse(BackpackSlots.isStorage(55, 54));
        assertFalse(BackpackSlots.isStorage(-1, 54));
    }

    @Test
    void emptyStaysEmpty() {
        assertTrue(BackpackSlots.storageOnly(List.<Integer>of(), i -> i, 54).isEmpty());
    }
}
