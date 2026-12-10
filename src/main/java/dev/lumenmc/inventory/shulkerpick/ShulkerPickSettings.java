package dev.lumenmc.inventory.shulkerpick;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** shulkerpick-server.json: what the server lets the Litematica hook take from, and how often. */
public final class ShulkerPickSettings {
    public static final List<String> ALL_SOURCES = List.of("inventory_shulkers", "backpack", "backpack_shulkers");

    public boolean enabled = true;
    /** Where to take from, in this order. The loose items of the plain inventory are Litematica's own business. */
    public List<String> sources = new ArrayList<>(ALL_SOURCES);
    /** A player is served at most once every this many ticks. */
    public int cooldownTicks = 4;

    public ShulkerPickSettings fix() {
        cooldownTicks = Math.max(0, Math.min(cooldownTicks, 200));
        List<String> clean = new ArrayList<>();
        if (sources == null) sources = ALL_SOURCES;
        for (String s : sources) {
            if (s == null) continue;
            String n = s.strip().toLowerCase(Locale.ROOT);
            if (ALL_SOURCES.contains(n) && !clean.contains(n)) clean.add(n);
        }
        sources = clean;
        return this;
    }
}
