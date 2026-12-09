package dev.lumenmc.inventory.tracker.logic;

import java.util.Locale;

/** File-safe name for the world or server a data file belongs to. */
public final class WorldKey {
    private WorldKey() {}

    public static String sanitize(String raw) {
        if (raw == null) return "unknown";
        String s = raw.strip().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]+", "_").replaceAll("^[._]+|_+$", "");
        if (s.length() > 80) s = s.substring(0, 80);
        return s.isEmpty() ? "unknown" : s;
    }

    public static String server(String address) { return "server-" + sanitize(address); }

    public static String world(String levelName) { return "world-" + sanitize(levelName); }
}
