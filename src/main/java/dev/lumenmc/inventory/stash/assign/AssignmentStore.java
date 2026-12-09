package dev.lumenmc.inventory.stash.assign;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.LoggerFactory;

/**
 * The assignments of one world, kept in {@code <world>/lumeninventory/assignments.json}. Writes are atomic. A file that cannot
 * be read is never written over: the store stays {@link #broken()} and refuses to save until it is fixed.
 */
public final class AssignmentStore {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final int VERSION = 1;

    /** What one scope (global, or one player) says about a chest. */
    public static final class Rule {
        public List<String> items = new ArrayList<>();
        public String icon = "";
        public String name = "";

        public boolean isEmpty() {
            return items.isEmpty() && icon.isEmpty() && name.isEmpty();
        }

        public Rule copy() {
            Rule r = new Rule();
            r.items.addAll(items);
            r.icon = icon;
            r.name = name;
            return r;
        }

        private Rule fix() {
            if (items == null) items = new ArrayList<>();
            items.removeIf(i -> i == null);
            if (icon == null) icon = "";
            if (name == null) name = "";
            return this;
        }
    }

    /** One container: a double chest is one entry, at its lower position, with the other half remembered. */
    public static final class Chest {
        public String dim;
        public int x;
        public int y;
        public int z;
        /** The other half of a double chest, or null. */
        public int[] other;
        /** The container was seen to be gone. The rules are kept: it may be rebuilt, and its items must not go elsewhere. */
        public boolean missing;
        public Rule global;
        public Map<String, Rule> personal = new LinkedHashMap<>();

        public boolean hasRules() {
            return global != null || !personal.isEmpty();
        }

        /** The rule of a scope: a player's UUID, or null for the global one. */
        public Rule rule(String owner) {
            return owner == null ? global : personal.get(owner);
        }

        public void setRule(String owner, Rule rule) {
            Rule r = rule == null || rule.isEmpty() ? null : rule;
            if (owner == null) global = r;
            else if (r == null) personal.remove(owner);
            else personal.put(owner, r);
        }
    }

    private static final class Root {
        int version = VERSION;
        List<Chest> chests = new ArrayList<>();
    }

    private final Path file;
    private final List<Chest> chests = new ArrayList<>();
    private boolean broken;

    private AssignmentStore(Path file) {
        this.file = file;
    }

    public static AssignmentStore load(Path file) {
        AssignmentStore s = new AssignmentStore(file);
        try {
            Root root = GSON.fromJson(Files.readString(file), Root.class);
            if (root == null || root.chests == null || root.version != VERSION) throw new IllegalStateException("not an assignments file");
            for (Chest c : root.chests) {
                if (c == null || c.dim == null || c.other != null && c.other.length != 3) throw new IllegalStateException("bad entry");
                if (c.personal == null) c.personal = new LinkedHashMap<>();
                if (c.global != null) c.global.fix();
                for (Rule r : c.personal.values()) if (r == null) throw new IllegalStateException("bad rule"); else r.fix();
                s.chests.add(c);
            }
        } catch (NoSuchFileException e) {
            // a world with no assignments yet
        } catch (IOException | RuntimeException e) {
            s.broken = true;
            s.chests.clear();
            LoggerFactory.getLogger("lumeninventory").error("Could not read {}; it is left as it is and assignments are off until it is fixed", file, e);
        }
        return s;
    }

    public boolean broken() {
        return broken;
    }

    public List<Chest> chests() {
        return chests;
    }

    /** The entry covering a position (either half), or null. */
    public Chest find(String dim, int x, int y, int z) {
        for (Chest c : chests) {
            if (!c.dim.equals(dim)) continue;
            if (c.x == x && c.y == y && c.z == z || c.other != null && c.other[0] == x && c.other[1] == y && c.other[2] == z) return c;
        }
        return null;
    }

    /** False when nothing was written (broken file, or the disk refused). */
    public boolean save() {
        if (broken) return false;
        chests.removeIf(c -> !c.hasRules());
        Root root = new Root();
        root.chests = chests;
        try {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, GSON.toJson(root));
            try {
                Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException e) {
            LoggerFactory.getLogger("lumeninventory").error("Could not write {}", file, e);
            return false;
        }
    }
}
