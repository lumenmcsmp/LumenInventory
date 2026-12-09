package dev.lumenmc.inventory.autoshulker.server;

import dev.lumenmc.inventory.autoshulker.net.PrefsPayload;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerPlayer;

/** What each connected player asked for. Players without the mod get the defaults (everything on, no locks). */
public final class PlayerPrefs {
    private static final PrefsPayload DEFAULT = new PrefsPayload(true, true, false, 0L);
    private static final Map<UUID, PrefsPayload> BY_PLAYER = new ConcurrentHashMap<>();

    private PlayerPrefs() {}

    /** Stores the player's prefs; a filter longer than the server's limit is cut and the player is told. */
    public static void set(ServerPlayer p, PrefsPayload prefs) {
        int max = ServerConfig.get().filterLimit();
        if (prefs.filter().entries().size() > max) {
            prefs = new PrefsPayload(prefs.autoPickup(), prefs.shiftClick(), prefs.skipLockedBoxes(), prefs.lockMask(),
                    prefs.always(), prefs.filter().limited(max));
            p.sendSystemMessage(net.minecraft.network.chat.Component.translatable("lumenautoshulker.filter_truncated", max));
        }
        BY_PLAYER.put(p.getUUID(), prefs);
    }

    public static void forget(ServerPlayer p) { BY_PLAYER.remove(p.getUUID()); }

    public static PrefsPayload of(ServerPlayer p) { return BY_PLAYER.getOrDefault(p.getUUID(), DEFAULT); }

    public static boolean pickup(ServerPlayer p) { return ServerConfig.get().autoPickup && of(p).autoPickup(); }

    public static boolean shiftClick(ServerPlayer p) { return ServerConfig.get().shiftClick && of(p).shiftClick(); }
}
