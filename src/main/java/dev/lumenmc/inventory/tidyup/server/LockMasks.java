package dev.lumenmc.inventory.tidyup.server;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** The lock mask each client last reported (see LocksSync), so server-side automatic actions respect item locks. */
public final class LockMasks {
    private static final Map<UUID, Long> MASKS = new ConcurrentHashMap<>();

    private LockMasks() {}

    public static void set(UUID id, long mask) { MASKS.put(id, mask); }

    public static long get(UUID id) { return MASKS.getOrDefault(id, 0L); }

    public static void remove(UUID id) { MASKS.remove(id); }
}
