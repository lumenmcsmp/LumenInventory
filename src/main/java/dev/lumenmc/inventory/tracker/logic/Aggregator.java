package dev.lumenmc.inventory.tracker.logic;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Turns the stacks of a container into one count per item. */
public final class Aggregator {
    private Aggregator() {}

    /** A stack as read from a slot. */
    public record Stack(String itemId, int count) {}

    /** Sums stacks per item id; empty slots (null, "minecraft:air", count <= 0) are ignored; biggest count first, then by id. */
    public static Map<String, Integer> aggregate(Iterable<Stack> stacks) {
        Map<String, Integer> sum = new LinkedHashMap<>();
        for (Stack s : stacks) {
            if (s == null || s.itemId() == null || s.count() <= 0 || s.itemId().equals("minecraft:air")) continue;
            sum.merge(s.itemId(), s.count(), Integer::sum);
        }
        List<Map.Entry<String, Integer>> sorted = new ArrayList<>(sum.entrySet());
        sorted.sort(Map.Entry.<String, Integer>comparingByValue(Comparator.reverseOrder()).thenComparing(Map.Entry.comparingByKey()));
        Map<String, Integer> out = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> e : sorted) out.put(e.getKey(), e.getValue());
        return out;
    }
}
