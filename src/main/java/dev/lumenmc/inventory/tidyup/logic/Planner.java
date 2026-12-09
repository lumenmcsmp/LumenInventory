package dev.lumenmc.inventory.tidyup.logic;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Computes the target layout of a sort: merges equal stacks, orders them, and fills only the
 * unlocked slots from the start, leaving locked slots untouched.
 */
public final class Planner {
    private Planner() {}

    /** Abstract stack: key identifies "same item + components", sortKey drives ordering. */
    public record Entry(String key, String sortKey, int count, int maxStack) {}

    /** Result: for each slot index, the entry placed there (null = empty). Locked slots keep their original index = null in result map. */
    public static List<Entry> sort(List<Entry> slots, LockSet locks, Comparator<Entry> order) {
        List<Entry> pool = new ArrayList<>();
        for (int i = 0; i < slots.size(); i++) {
            Entry e = slots.get(i);
            if (e != null && !locks.isLocked(i)) pool.add(e);
        }
        List<Entry> merged = merge(pool);
        merged.sort(order);
        List<Entry> out = new ArrayList<>(slots.size());
        int next = 0;
        for (int i = 0; i < slots.size(); i++) {
            if (locks.isLocked(i)) {
                out.add(slots.get(i));
            } else {
                out.add(next < merged.size() ? merged.get(next++) : null);
            }
        }
        return out;
    }

    /** Merge entries with the same key into full stacks plus one remainder. */
    static List<Entry> merge(List<Entry> in) {
        java.util.LinkedHashMap<String, List<Entry>> byKey = new java.util.LinkedHashMap<>();
        for (Entry e : in) byKey.computeIfAbsent(e.key(), k -> new ArrayList<>()).add(e);
        List<Entry> out = new ArrayList<>();
        for (List<Entry> group : byKey.values()) {
            Entry first = group.get(0);
            long total = 0;
            for (Entry e : group) total += e.count();
            int max = Math.max(1, first.maxStack());
            while (total > 0) {
                int c = (int) Math.min(max, total);
                out.add(new Entry(first.key(), first.sortKey(), c, first.maxStack()));
                total -= c;
            }
        }
        return out;
    }
}
