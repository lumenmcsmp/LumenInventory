package dev.lumenmc.inventory.craft.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;

/** Headless dedicated-server test of crafting: stonecutter sequences and crafting from shulkers. Exits 0 or 1. */
public class CraftServerTest implements ModInitializer {
    private int ticks;
    private final List<String> failures = new ArrayList<>();

    @Override
    public void onInitialize() {
        if (!"craft".equals(System.getProperty("lumeninventory.servertest"))) return;
        ServerTickEvents.END_SERVER_TICK.register(this::tick);
    }

    private void tick(MinecraftServer server) {
        if (++ticks != 40) return;
        BiConsumer<Boolean, String> ck = (ok, what) -> {
            if (!ok) {
                failures.add(what);
                System.out.println("[LumenInventory test] FAIL: " + what);
            }
        };
        try {
            ServerLevel level = server.overworld();
            int x = 2000, z = 2000;
            for (int cx = (x - 48) >> 4; cx <= (x + 48) >> 4; cx++)
                for (int cz = (z - 48) >> 4; cz <= (z + 48) >> 4; cz++) {
                    level.setChunkForced(cx, cz, true);
                    level.getChunk(cx, cz);
                }
            BlockPos center = new BlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), z);
            ServerPlayer player = FakePlayer.get(level);
            player.setPos(center.getX() + 0.5, center.getY(), center.getZ() + 0.5);
            run(player, center, ck);
        } catch (Throwable t) {
            t.printStackTrace();
            failures.add("exception " + t);
        }
        System.out.println("[LumenInventory test] craft suite: " + (failures.isEmpty() ? "PASSED" : "FAILED " + failures.size()));
        Runtime.getRuntime().halt(failures.isEmpty() ? 0 : 1);
    }

    private void run(ServerPlayer player, BlockPos center, BiConsumer<Boolean, String> ck) {
        StonecutterCheck.run(player, center.offset(2, 0, 0), ck);
        ShulkerCraftCheck.run(player, center.offset(-2, 0, 0), ck);
    }
}
