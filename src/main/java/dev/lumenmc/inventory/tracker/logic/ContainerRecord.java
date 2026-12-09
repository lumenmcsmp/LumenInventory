package dev.lumenmc.inventory.tracker.logic;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What one container held the last time it was seen. A double chest is one record: the primary position plus the other half.
 * {@code panel} marks a record that came from the LumenMC panel (never saved to disk).
 */
public final class ContainerRecord {
    public String dim = "minecraft:overworld";
    public int x;
    public int y;
    public int z;
    /** True for a double chest; {@code x2,y2,z2} is then the other half. */
    public boolean dbl;
    public int x2;
    public int y2;
    public int z2;
    /** "chest", "barrel", "shulker" (placed) or, for panel records, "panel". */
    public String kind = "chest";
    /** Item id to total count, biggest first. */
    public Map<String, Integer> items = new LinkedHashMap<>();
    /** Epoch millis of the last time it was seen (panel records: when they were fetched). */
    public long time;
    /** Free label (panel zone id), may be empty. */
    public String label = "";
    public transient boolean panel;

    public ContainerRecord() {}

    public ContainerRecord(String dim, int x, int y, int z, String kind, Map<String, Integer> items, long time) {
        this.dim = dim;
        this.x = x;
        this.y = y;
        this.z = z;
        this.kind = kind;
        this.items = items;
        this.time = time;
    }

    public ContainerRecord withSecond(int x2, int y2, int z2) {
        this.dbl = true;
        this.x2 = x2;
        this.y2 = y2;
        this.z2 = z2;
        return this;
    }

    public String key() { return dim + "|" + x + "," + y + "," + z; }

    public boolean covers(String d, int px, int py, int pz) {
        return dim.equals(d) && (x == px && y == py && z == pz || dbl && x2 == px && y2 == py && z2 == pz);
    }

    public int total() {
        int t = 0;
        for (int c : items.values()) t += c;
        return t;
    }
}
