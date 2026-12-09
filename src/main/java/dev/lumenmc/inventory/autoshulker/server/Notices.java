package dev.lumenmc.inventory.autoshulker.server;

import dev.lumenmc.inventory.autoshulker.net.StoredNotice;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Collects what was stored during a tick and sends one notice per player at the end of it (a pickup burst is one message). */
public final class Notices {
    private record Pending(ServerPlayer player, int count, String item) {}

    private static final Map<UUID, Pending> PENDING = new LinkedHashMap<>();

    private Notices() {}

    public static void record(ServerPlayer p, ItemStack like, int moved) {
        if (moved <= 0 || !ServerPlayNetworking.canSend(p, StoredNotice.TYPE)) return;
        String id = BuiltInRegistries.ITEM.getKey(like.getItem()).toString();
        PENDING.merge(p.getUUID(), new Pending(p, moved, id), (a, b) -> new Pending(a.player, a.count + b.count, b.item));
    }

    public static void flush(MinecraftServer server) {
        if (PENDING.isEmpty()) return;
        for (Pending n : PENDING.values()) ServerPlayNetworking.send(n.player, new StoredNotice(n.count, n.item));
        PENDING.clear();
    }

    public static void forget(ServerPlayer p) { PENDING.remove(p.getUUID()); }
}
