package dev.lumenmc.inventory.tidyup.server;

import dev.lumenmc.inventory.core.backpack.BackpackBridge;
import dev.lumenmc.inventory.tidyup.logic.Refill;
import dev.lumenmc.inventory.tidyup.logic.SlotScope;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * With LumenBackpacks: when the last item of a hotbar slot is used up (block placed, food eaten, tool broken...) the slot is
 * refilled from the player's backpacks and the shulkers inside them. Detected by watching the hotbar every tick; a
 * single item that vanished because it was dropped or swapped to the off hand is not a refill. Locked slots are left alone.
 */
public final class AutoRefill {
    private static final Map<UUID, ItemStack[]> PREV = new HashMap<>();
    /** Hotbar slot that held a tool on loan from a backpack when {@link #PREV} was taken. */
    private static final Map<UUID, Integer> LOAN = new HashMap<>();

    private AutoRefill() {}

    public static void tick(MinecraftServer server) {
        ServerConfig cfg = ServerConfig.get();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) tickPlayer(p, cfg);
    }

    public static void tickPlayer(ServerPlayer p, ServerConfig cfg) {
        {
            ItemStack[] prev = PREV.computeIfAbsent(p.getUUID(), k -> new ItemStack[9]);
            int[] before = new int[9], now = new int[9];
            for (int i = 0; i < 9; i++) {
                before[i] = prev[i] == null ? 0 : prev[i].getCount();
                now[i] = p.getInventory().getItem(i).getCount();
            }
            boolean active = cfg.enabled && cfg.backpackRefill && p.isAlive() && !p.isSpectator();
            // only with no other menu open (with the inventory screen open, moving a single item is not "use")
            if (active && p.containerMenu == p.inventoryMenu && p.inventoryMenu.getCarried().isEmpty()) {
                long locks = LockMasks.get(p.getUUID());
                int loaned = LOAN.getOrDefault(p.getUUID(), -1);
                for (int i : Refill.usedUp(before, now)) {
                    // a borrowed tool going back to its backpack is not "used up"
                    if (SlotScope.isLocked(locks, i) || i == loaned || i == BackpackBridge.loanSlot(p)) continue;
                    ItemStack like = prev[i];
                    if (movedAway(p, like)) continue;
                    BackpackBridge.restoreHand(p);
                    if (!p.getInventory().getItem(i).isEmpty()) continue;
                    Slot slot = p.inventoryMenu.getSlot(36 + i); // hotbar slots are menu slots 36..44
                    try {
                        BackpackRefill.refill(p, slot, like, cfg.backpackRefillShulkers);
                    } catch (RuntimeException e) {
                        dev.lumenmc.inventory.tidyup.TidyUpModule.LOGGER.error("Hotbar refill failed", e);
                    }
                }
            }
            for (int i = 0; i < 9; i++) prev[i] = p.getInventory().getItem(i).copy();
            LOAN.put(p.getUUID(), BackpackBridge.loanSlot(p));
        }
    }

    public static void forget(UUID id) {
        PREV.remove(id);
        LOAN.remove(id);
    }

    /** True when the item did not get used up but was dropped just now or moved to the off hand. */
    private static boolean movedAway(ServerPlayer p, ItemStack like) {
        if (ItemStack.isSameItem(p.getOffhandItem(), like)) return true;
        List<ItemEntity> drops = p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(4),
                e -> e.tickCount <= 3 && ItemStack.isSameItem(e.getItem(), like));
        return !drops.isEmpty();
    }
}
