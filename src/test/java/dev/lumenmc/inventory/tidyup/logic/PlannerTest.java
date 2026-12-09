package dev.lumenmc.inventory.tidyup.logic;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.Test;

class PlannerTest {
    private static Planner.Entry e(String k, int c) { return new Planner.Entry(k, k, c, 64); }

    private static final Comparator<Planner.Entry> BY_KEY = Comparator.comparing(Planner.Entry::sortKey);

    @Test
    void mergesAndOrders() {
        List<Planner.Entry> in = Arrays.asList(e("b", 40), null, e("a", 10), e("b", 40));
        List<Planner.Entry> out = Planner.sort(in, LockSet.none(), BY_KEY);
        assertEquals("a", out.get(0).key());
        assertEquals(64, out.get(1).count());
        assertEquals(16, out.get(2).count());
        assertNull(out.get(3));
    }

    @Test
    void lockedSlotsStayPut() {
        List<Planner.Entry> in = Arrays.asList(e("z", 1), e("b", 5), e("a", 5));
        List<Planner.Entry> out = Planner.sort(in, LockSet.none().with(0, true), BY_KEY);
        assertEquals("z", out.get(0).key());
        assertEquals("a", out.get(1).key());
        assertEquals("b", out.get(2).key());
    }

    @Test
    void conservesTotals() {
        List<Planner.Entry> in = Arrays.asList(e("a", 63), e("a", 63), e("a", 2));
        long total = Planner.sort(in, LockSet.none(), BY_KEY).stream()
                .filter(x -> x != null).mapToLong(Planner.Entry::count).sum();
        assertEquals(128, total);
    }

    @Test
    void lockSetBounds() {
        assertFalse(LockSet.none().isLocked(-1));
        assertFalse(LockSet.none().isLocked(64));
        assertTrue(LockSet.none().with(63, true).isLocked(63));
    }
}
