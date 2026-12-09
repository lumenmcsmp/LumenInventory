package dev.lumenmc.inventory.restock;

import dev.lumenmc.inventory.core.source.ItemSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * What AutoRestock does, as written in restock-server.json (defaults and limits), restock-client.json (a player's own choice)
 * and sent from one to the other.
 */
public final class RestockSettings {
    public static final int MAX_THRESHOLD = 63;
    public static final int MAX_EXCLUDED = 100;
    public static final List<String> ALL_SOURCES = List.of("inventory", "inventory_shulkers", "backpack", "backpack_shulkers");

    public boolean enabled = true;
    /** Watch the off hand too. */
    public boolean offhand = false;
    /** 0 = refill only when the last one is used up; otherwise also when using one leaves this many or fewer. */
    public int threshold = 0;
    /** Replace a broken tool with another one of the same item. */
    public boolean tools = true;
    public boolean food = true;
    public boolean blocks = true;
    /** Potions, stacked ones included. */
    public boolean potions = true;
    /** Everything else (torches, pearls, rockets...). */
    public boolean other = true;
    /** Where to take from, in this order: inventory, inventory_shulkers, backpack, backpack_shulkers. */
    public List<String> sources = new ArrayList<>(ALL_SOURCES);
    /** Item ids or #tags that are never restocked. */
    public List<String> excludedItems = new ArrayList<>();

    public RestockSettings copy() {
        RestockSettings c = new RestockSettings();
        c.enabled = enabled;
        c.offhand = offhand;
        c.threshold = threshold;
        c.tools = tools;
        c.food = food;
        c.blocks = blocks;
        c.potions = potions;
        c.other = other;
        c.sources = new ArrayList<>(sources);
        c.excludedItems = new ArrayList<>(excludedItems);
        return c;
    }

    /** Puts a hand-edited or received value back in range; unknown sources are dropped. */
    public RestockSettings fix() {
        threshold = Math.max(0, Math.min(threshold, MAX_THRESHOLD));
        List<String> clean = new ArrayList<>();
        if (sources == null) sources = ALL_SOURCES;
        for (String s : sources) {
            if (s == null) continue;
            String n = s.strip().toLowerCase(Locale.ROOT);
            if (ALL_SOURCES.contains(n) && !clean.contains(n)) clean.add(n);
        }
        sources = clean;
        List<String> excluded = new ArrayList<>();
        if (excludedItems != null) {
            for (String s : excludedItems) {
                if (s != null && !s.isBlank() && excluded.size() < MAX_EXCLUDED) excluded.add(s.strip().toLowerCase(Locale.ROOT));
            }
        }
        excludedItems = excluded;
        return this;
    }

    public static ItemSource.Type type(String source) {
        return switch (source) {
            case "inventory" -> ItemSource.Type.INVENTORY;
            case "inventory_shulkers" -> ItemSource.Type.INVENTORY_SHULKER;
            case "backpack" -> ItemSource.Type.BACKPACK;
            default -> ItemSource.Type.BACKPACK_SHULKER;
        };
    }
}
