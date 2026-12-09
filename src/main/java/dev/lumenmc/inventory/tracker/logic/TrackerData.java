package dev.lumenmc.inventory.tracker.logic;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Every container remembered for one world or server. Saved as JSON; a broken file is set aside, never crashes the game. */
public final class TrackerData {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static final int VERSION = 1;
    /** A data file bigger than this is treated as broken (set aside) instead of being read into memory. */
    public static final long MAX_FILE_BYTES = 64L * 1024 * 1024;

    private static final class File {
        int version = VERSION;
        List<ContainerRecord> containers = new ArrayList<>();
    }

    private final Map<String, ContainerRecord> byKey = new LinkedHashMap<>();

    public List<ContainerRecord> all() { return List.copyOf(byKey.values()); }

    public int size() { return byKey.size(); }

    /** Stores the record, replacing whatever was remembered at the same spot (single chests that became half of a double one too). */
    public void record(ContainerRecord r) {
        byKey.values().removeIf(old -> old.covers(r.dim, r.x, r.y, r.z) || r.dbl && old.covers(r.dim, r.x2, r.y2, r.z2));
        byKey.put(r.key(), r);
    }

    /** Forgets the container that covers this block. Returns true when something was removed. */
    public boolean removeAt(String dim, int x, int y, int z) {
        return byKey.values().removeIf(old -> old.covers(dim, x, y, z));
    }

    public boolean remove(ContainerRecord r) { return byKey.remove(r.key()) != null; }

    public static TrackerData load(Path file) {
        TrackerData d = new TrackerData();
        if (!Files.exists(file)) return d;
        try {
            if (Files.size(file) > MAX_FILE_BYTES) throw new IOException("file too big");
            File f = GSON.fromJson(Files.readString(file), File.class);
            if (f != null && f.containers != null) {
                for (ContainerRecord r : f.containers) {
                    if (!sanitize(r)) continue;
                    d.byKey.put(r.key(), r);
                }
            }
        } catch (IOException | RuntimeException e) {
            try {
                Files.move(file, file.resolveSibling(file.getFileName() + ".broken"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException ignored) {
                // nothing else to do: start empty
            }
            return new TrackerData();
        }
        return d;
    }

    /** Repairs a record read from disk (hand-edited or older files): null fields, null or non-positive counts. False when it is unusable. */
    static boolean sanitize(ContainerRecord r) {
        if (r == null || r.dim == null || r.dim.isBlank() || r.items == null) return false;
        if (r.kind == null || r.kind.isBlank()) r.kind = "chest";
        if (r.label == null) r.label = "";
        Map<String, Integer> clean = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> e : r.items.entrySet()) {
            if (e.getKey() != null && e.getValue() != null && e.getValue() > 0) clean.put(e.getKey(), e.getValue());
        }
        r.items = clean;
        return true;
    }

    public void save(Path file) throws IOException {
        File f = new File();
        f.containers = new ArrayList<>(byKey.values());
        Files.createDirectories(file.getParent());
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(tmp, GSON.toJson(f));
        Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }
}
