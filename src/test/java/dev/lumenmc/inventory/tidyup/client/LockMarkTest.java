package dev.lumenmc.inventory.tidyup.client;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class LockMarkTest {
    @Test
    void padlockIconIsRectangularAndSymmetric() {
        for (String row : LockMark.ICON) {
            assertEquals(LockMark.ICON_W, row.length());
            assertTrue(row.matches("[.OX]+"));
            assertEquals(row, new StringBuilder(row).reverse().toString());
        }
        assertTrue(LockMark.ICON_H <= 16 && LockMark.ICON_W <= 16);
    }

    @Test
    void iconScaleGrowsWithSizeAndFitsTheSlot() {
        assertEquals(1, LockMark.scale(LockMark.DEFAULT_RADIUS));
        assertEquals(1, LockMark.scale(1));
        assertEquals(LockMark.MAX_SCALE, LockMark.scale(LockMark.MAX_RADIUS));
        assertTrue(LockMark.ICON_W * LockMark.scale(99) <= 16 + 2);
    }

    @Test
    void parsesColours() {
        assertEquals(0xD03030, LockMark.parseColor("#D03030"));
        assertEquals(0x00FF80, LockMark.parseColor("00ff80"));
        assertNull(LockMark.parseColor("#12345"));
        assertNull(LockMark.parseColor("zzzzzz"));
        assertNull(LockMark.parseColor(null));
    }

    @Test
    void opacityBecomesAlpha() {
        assertEquals(0xFF, LockMark.argb("#112233", 100) >>> 24);
        assertEquals(0x00, LockMark.argb("#112233", 0) >>> 24);
        assertEquals(0x80, LockMark.argb("#112233", 50) >>> 24);
        assertEquals(0xFF, LockMark.argb("#112233", 500) >>> 24);
        assertEquals(0xD03030, LockMark.argb("bad", 100) & 0xFFFFFF);
    }

    @Test
    void radiusIsClampedAndScales() {
        assertEquals(1, LockMark.clampRadius(-5));
        assertEquals(LockMark.MAX_RADIUS, LockMark.clampRadius(99));
    }
}
