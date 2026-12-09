package dev.lumenmc.inventory.restock;

import static dev.lumenmc.inventory.restock.RestockRules.Event.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class RestockRulesTest {
    private static RestockRules.Event of(int before, int now, boolean same, boolean remainder, int totalBefore, int totalNow, int threshold) {
        return RestockRules.event(before, now, same, remainder, totalBefore, totalNow, threshold);
    }

    @Test
    void onlyConsumingTheLastOneOrCrossingTheThresholdCounts() {
        assertEquals(USED_UP, of(1, 0, false, false, 1, 0, 0));
        assertEquals(NONE, of(5, 0, false, false, 5, 0, 0), "a whole stack gone at once was moved or dropped");
        assertEquals(NONE, of(1, 0, false, false, 7, 7, 0), "moved to another slot: nothing was used");
        assertEquals(REMAINDER, of(1, 1, false, true, 1, 0, 0));
        assertEquals(NONE, of(9, 8, true, false, 9, 8, 0));
        assertEquals(LOW, of(9, 8, true, false, 9, 8, 8));
        assertEquals(NONE, of(9, 4, true, false, 9, 4, 8), "five at once is not use");
        assertEquals(NONE, of(1, 1, false, false, 2, 1, 8), "swapped for another item");
    }

    @Test
    void settingsFromFilesAndPacketsArePutBackInRange() {
        RestockSettings s = new RestockSettings();
        s.threshold = 500;
        s.sources = new java.util.ArrayList<>(List.of("Backpack", "nonsense", "backpack", "inventory"));
        s.excludedItems = null;
        s.fix();
        assertEquals(RestockSettings.MAX_THRESHOLD, s.threshold);
        assertEquals(List.of("backpack", "inventory"), s.sources);
        assertEquals(List.of(), s.excludedItems);
    }
}
