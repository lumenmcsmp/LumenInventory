package dev.lumenmc.inventory.craft;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Where crafting may take ingredients from besides the inventory. In craft-server.json it is what the server allows; in
 * craft-client.json (or set with {@code /lumen craft}) it is what a player wants. Only what both say yes to is used.
 */
public final class CraftSettings {
    public static final int MAX_EXCLUDED = 100;

    public boolean enabled = true;
    public boolean inventoryShulkers = true;
    public boolean backpack = true;
    public boolean backpackShulkers = true;
    /** Containers within StashRange's reach, at a crafting table only. Off unless the player asks for it. */
    public boolean containers = false;
    /** Item ids or #tags never taken from shulkers, backpacks or containers. */
    public List<String> excludedItems = new ArrayList<>();

    /** The server file allows containers by default; players still have to turn them on. */
    public static CraftSettings serverDefaults() {
        CraftSettings s = new CraftSettings();
        s.containers = true;
        return s;
    }

    public CraftSettings copy() {
        CraftSettings c = new CraftSettings();
        c.enabled = enabled;
        c.inventoryShulkers = inventoryShulkers;
        c.backpack = backpack;
        c.backpackShulkers = backpackShulkers;
        c.containers = containers;
        c.excludedItems = new ArrayList<>(excludedItems);
        return c;
    }

    public CraftSettings fix() {
        List<String> clean = new ArrayList<>();
        if (excludedItems != null) {
            for (String s : excludedItems) {
                if (s != null && !s.isBlank() && clean.size() < MAX_EXCLUDED) clean.add(s.strip().toLowerCase(Locale.ROOT));
            }
        }
        excludedItems = clean;
        return this;
    }

    /** What the player wants, limited to what the server allows. */
    public static CraftSettings effective(CraftSettings server, CraftSettings player) {
        CraftSettings out = player.copy();
        out.enabled &= server.enabled;
        out.inventoryShulkers &= server.inventoryShulkers;
        out.backpack &= server.backpack;
        out.backpackShulkers &= server.backpackShulkers;
        out.containers &= server.containers;
        for (String e : server.excludedItems) if (!out.excludedItems.contains(e)) out.excludedItems.add(e);
        return out;
    }
}
