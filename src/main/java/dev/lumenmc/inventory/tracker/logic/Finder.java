package dev.lumenmc.inventory.tracker.logic;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.function.Predicate;

/** Flattens remembered containers into one row per (container, item) and offers the filters and sorts of the search screen. */
public final class Finder {
    private Finder() {}

    /** One item in one container; {@code name} is the display name used for searching. */
    public record Hit(String itemId, String name, int count, ContainerRecord rec) {
        public String id() { return rec.key() + "#" + itemId + (rec.panel ? "@panel" : ""); }

        public String searchText() { return name + ' ' + itemId; }
    }

    public static List<Hit> flatten(List<ContainerRecord> records, Function<String, String> nameOf) {
        List<Hit> out = new ArrayList<>();
        for (ContainerRecord r : records) {
            for (var e : r.items.entrySet()) {
                if (e.getValue() > 0) out.add(new Hit(e.getKey(), nameOf.apply(e.getKey()), e.getValue(), r));
            }
        }
        return out;
    }

    /** True when every word of the query appears in the text (case-insensitive, "_" counts as a space). */
    public static boolean matches(String query, String text) {
        if (query == null || query.isBlank()) return true;
        String t = text.toLowerCase(Locale.ROOT).replace('_', ' ');
        for (String w : query.toLowerCase(Locale.ROOT).strip().replace('_', ' ').split("\\s+")) {
            if (!t.contains(w)) return false;
        }
        return true;
    }

    /** Straight-line distance in blocks to the container; infinite when it is in another dimension. */
    public static double distance(ContainerRecord r, String dim, double px, double py, double pz) {
        if (!r.dim.equals(dim)) return Double.POSITIVE_INFINITY;
        double dx = r.x - px, dy = r.y - py, dz = r.z - pz;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    public static Predicate<Hit> inDimension(String dim) { return h -> h.rec().dim.equals(dim); }

    public static Predicate<Hit> within(double blocks, String dim, double px, double py, double pz) {
        return h -> distance(h.rec(), dim, px, py, pz) <= blocks;
    }

    public static Predicate<Hit> fromPanel(boolean panel) { return h -> h.rec().panel == panel; }

    public static Comparator<Hit> nearest(String dim, double px, double py, double pz) {
        return Comparator.comparingDouble((Hit h) -> distance(h.rec(), dim, px, py, pz)).thenComparing(Comparator.comparingInt(Hit::count).reversed());
    }

    public static Comparator<Hit> mostItems() {
        return Comparator.comparingInt(Hit::count).reversed().thenComparing(Hit::name);
    }

    public static Comparator<Hit> newest() {
        return Comparator.comparingLong((Hit h) -> h.rec().time).reversed().thenComparing(Hit::name);
    }

    public enum Unit { NOW, MINUTES, HOURS, DAYS }

    public record Age(Unit unit, long n) {}

    public static Age age(long millis) {
        long s = Math.max(0, millis) / 1000;
        if (s < 60) return new Age(Unit.NOW, 0);
        if (s < 3600) return new Age(Unit.MINUTES, s / 60);
        if (s < 86400) return new Age(Unit.HOURS, s / 3600);
        return new Age(Unit.DAYS, s / 86400);
    }

    /** "overworld" from "minecraft:overworld". */
    public static String shortDim(String dim) {
        return dim.startsWith("minecraft:") ? dim.substring("minecraft:".length()) : dim;
    }
}
