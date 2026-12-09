package dev.lumenmc.inventory.autoshulker.client;

import dev.lumenmc.inventory.autoshulker.net.PrefsPayload;
import dev.lumenmc.inventory.autoshulker.net.StoredNotice;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;

/** Sends the player's switches (and TidyUp's lock mask) to the server and shows what it stored. All decisions are the server's. */
public final class AutoShulkerClient {
    private static PrefsPayload lastSent;

    public static void init() {
        ClientConfig.load();
        ClientPlayNetworking.registerGlobalReceiver(StoredNotice.TYPE, (payload, ctx) -> ctx.client().execute(() -> show(payload)));
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> lastSent = null);
        // Cheap poll: the payload is only sent when something differs from what the server already has.
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.player == null || !ClientPlayNetworking.canSend(PrefsPayload.TYPE)) return;
            ClientConfig c = ClientConfig.get();
            PrefsPayload now = new PrefsPayload(c.autoPickup, c.shiftClick, c.skipLockedBoxes, ClientConfig.tidyMask(), c.alwaysStore, ClientConfig.filter());
            if (!now.equals(lastSent)) {
                ClientPlayNetworking.send(now);
                lastSent = now;
            }
        });
    }

    private static void show(StoredNotice n) {
        ClientConfig c = ClientConfig.get();
        Minecraft mc = Minecraft.getInstance();
        Identifier id = Identifier.tryParse(n.itemId());
        Component item = id == null ? Component.literal(n.itemId()) : new net.minecraft.world.item.ItemStack(BuiltInRegistries.ITEM.getValue(id)).getHoverName();
        if (c.actionBar && mc.player != null) mc.player.sendOverlayMessage(Component.translatable("lumenautoshulker.stored", n.count(), item));
        if (c.sound) mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ITEM_PICKUP, 1.2f));
    }
}
