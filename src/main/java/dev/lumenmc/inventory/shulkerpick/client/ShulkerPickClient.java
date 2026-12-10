package dev.lumenmc.inventory.shulkerpick.client;

import dev.lumenmc.inventory.core.ConfigFiles;
import dev.lumenmc.inventory.core.JsonFile;
import dev.lumenmc.inventory.shulkerpick.net.ShulkerPickPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * The client half of "Easy Place from shulkers": called by the Litematica hook (mixin/litematica) when Easy Place or Pick Block
 * needs an item that has no loose copy in the inventory. Nothing here runs without Litematica.
 */
public final class ShulkerPickClient {
    /** shulkerpick-client.json */
    public static final class Settings {
        public boolean enabled = true;
    }

    public static final JsonFile<Settings> CONFIG = new JsonFile<>(() -> ConfigFiles.file("shulkerpick-client.json"),
            Settings.class, Settings::new, s -> s);

    /** Ticks to wait between two requests: the server answers within a couple of ticks, and Easy Place calls us every tick. */
    private static final int WAIT = 8;
    private static long lastRequest = Long.MIN_VALUE;

    private ShulkerPickClient() {}

    public static void init() {
        CONFIG.load();
    }

    /**
     * @param hotbarSlot the slot Litematica would use (its own pick-block slots setting), or -1 if none is allowed
     * @return true if the request was sent or is still pending, so the caller must not do anything else this tick
     */
    public static boolean request(Minecraft mc, ItemStack stack, int hotbarSlot) {
        if (!CONFIG.get().enabled || mc.player == null || mc.level == null || mc.player.isCreative() || stack.isEmpty()
                || hotbarSlot < 0 || hotbarSlot > 8 || !ClientPlayNetworking.canSend(ShulkerPickPayload.TYPE)) {
            return false;
        }
        Inventory inv = mc.player.getInventory();
        // the same slot stays selected while the item travels, so it is in hand when it arrives
        inv.setSelectedSlot(hotbarSlot);
        long now = mc.level.getGameTime();
        if (now - lastRequest >= WAIT) {
            lastRequest = now;
            ClientPlayNetworking.send(new ShulkerPickPayload(hotbarSlot, stack.copyWithCount(1)));
        }
        return true;
    }
}
