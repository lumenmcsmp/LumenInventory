package dev.lumenmc.inventory.tidyup.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ButtonLayoutTest {
    @Test
    void firstRowIsFlushWithWindowTop() {
        assertEquals(100, ButtonLayout.cell(200, 100, 0, 0)[1]);
    }

    @Test
    void rowsGrowDownwards() {
        int step = ButtonLayout.HEIGHT + ButtonLayout.GAP;
        assertEquals(100 + step, ButtonLayout.cell(200, 100, 1, 0)[1]);
        assertEquals(100 + 2 * step, ButtonLayout.cell(200, 100, 2, 0)[1]);
    }

    @Test
    void lastColumnEndsJustLeftOfTheWindow() {
        int[] last = ButtonLayout.cell(200, 100, 0, ButtonLayout.COLS - 1);
        assertEquals(200 - ButtonLayout.GAP, last[0] + ButtonLayout.WIDTH);
    }

    @Test
    void columnsGrowLeftwardsWithoutOverlap() {
        for (int c = 0; c < ButtonLayout.COLS - 1; c++) {
            int a = ButtonLayout.cell(200, 100, 0, c)[0], b = ButtonLayout.cell(200, 100, 0, c + 1)[0];
            assertTrue(a + ButtonLayout.WIDTH < b, "columns overlap");
        }
    }

    @Test
    void followsTheWindow() {
        int[] a = ButtonLayout.cell(200, 100, 1, 1), b = ButtonLayout.cell(230, 90, 1, 1);
        assertArrayEquals(new int[]{a[0] + 30, a[1] - 10}, b);
    }
}
