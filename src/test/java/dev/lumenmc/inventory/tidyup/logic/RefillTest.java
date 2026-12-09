package dev.lumenmc.inventory.tidyup.logic;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class RefillTest {
    /** A fake source holding {@code left} items, handing them out in pieces of at most 'piece'. */
    static final class Fake implements Refill.Stash<Integer> {
        int left;
        final int piece;
        Fake(int left, int piece) { this.left = left; this.piece = piece; }
        @Override public List<Integer> take(int max) {
            List<Integer> out = new ArrayList<>();
            int want = max;
            while (want > 0 && left > 0) {
                int n = Math.min(Math.min(want, left), piece);
                out.add(n);
                left -= n;
                want -= n;
            }
            return out;
        }
    }

    private static int run(int have, int cap, List<Fake> stashes, List<Integer> got) {
        return Refill.topUp(have, cap, i -> i, stashes, got::add);
    }

    @Test
    void takesOnlyTheRoomLeft() {
        Fake a = new Fake(100, 64);
        List<Integer> got = new ArrayList<>();
        assertEquals(54, run(10, 64, List.of(a), got));
        assertEquals(46, a.left);
        assertEquals(54, got.stream().mapToInt(i -> i).sum());
    }

    @Test
    void firstSourceFirstThenTheNext() {
        Fake loose = new Fake(40, 64), box = new Fake(500, 64);
        assertEquals(63, run(1, 64, List.of(loose, box), new ArrayList<>()));
        assertEquals(0, loose.left);
        assertEquals(477, box.left);
    }

    @Test
    void notEnoughStockGivesWhatThereIs() {
        Fake a = new Fake(5, 64), b = new Fake(3, 64);
        assertEquals(8, run(0, 64, List.of(a, b), new ArrayList<>()));
    }

    @Test
    void fullStackTakesNothing() {
        Fake a = new Fake(10, 64);
        assertEquals(0, run(64, 64, List.of(a), new ArrayList<>()));
        assertEquals(10, a.left);
    }

    @Test
    void unstackableToolRefillsOnlyWhenEmpty() {
        Fake a = new Fake(3, 1);
        assertEquals(0, run(1, 1, List.of(a), new ArrayList<>()));
        List<Integer> got = new ArrayList<>();
        assertEquals(1, run(0, 1, List.of(a), got));
        assertEquals(List.of(1), got);
    }

    @Test
    void conservesItems() {
        for (int have = 0; have <= 64; have += 7) {
            Fake a = new Fake(30, 16), b = new Fake(50, 20);
            int before = have + a.left + b.left;
            List<Integer> got = new ArrayList<>();
            int taken = run(have, 64, List.of(a, b), got);
            assertEquals(before, have + taken + a.left + b.left);
            assertTrue(have + taken <= 64);
        }
    }

    @Test
    void usedUpOnlyWhenTheLastItemGoes() {
        int[] before = {1, 5, 1, 0, 1, 64, 1, 0, 2};
        int[] now    = {0, 0, 1, 0, 0, 0,  0, 0, 0};
        assertEquals(List.of(0, 4, 6), Refill.usedUp(before, now));
    }
}
