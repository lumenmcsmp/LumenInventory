package dev.lumenmc.inventory.craft.client;

import dev.lumenmc.inventory.core.ConfigFiles;
import dev.lumenmc.inventory.core.JsonFile;
import dev.lumenmc.inventory.craft.CraftSettings;
import dev.lumenmc.inventory.craft.net.CraftExtrasPayload;
import dev.lumenmc.inventory.craft.net.CraftPeekPayload;
import dev.lumenmc.inventory.craft.net.CraftPrefsPayload;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.world.entity.player.StackedItemContents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Sends the player's choices and keeps the server's list of what else the open crafting window can use. */
public final class CraftClient {
    public static final JsonFile<CraftSettings> CONFIG = new JsonFile<>(() -> ConfigFiles.file("craft-client.json"),
            CraftSettings.class, CraftSettings::new, CraftSettings::fix);
    private static final int REFRESH_TICKS = 20;
    private static boolean dirty = true;
    private static int containerId = -1;
    private static Map<Item, Integer> extras = Map.of();
    private static int ticks;
    private static int seenChanges = -1;

    private CraftClient() {}

    public static void init() {
        CONFIG.load();
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            dirty = true;
            forget();
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> forget());
        ClientPlayNetworking.registerGlobalReceiver(CraftExtrasPayload.TYPE, (payload, ctx) -> ctx.client().execute(() -> {
            boolean changed = payload.containerId() != containerId || !payload.items().equals(extras);
            containerId = payload.containerId();
            extras = payload.items();
            // the book only recounts when the inventory says it changed
            if (changed && ctx.client().player != null) {
                ctx.client().player.getInventory().setChanged();
                seenChanges = ctx.client().player.getInventory().getTimesChanged();
            }
        }));
        ClientTickEvents.END_CLIENT_TICK.register(CraftClient::tick);
    }

    private static void tick(Minecraft mc) {
        if (mc.player == null || !ClientPlayNetworking.canSend(CraftPrefsPayload.TYPE)) return;
        if (dirty) {
            ClientPlayNetworking.send(new CraftPrefsPayload(CONFIG.get().copy().fix()));
            dirty = false;
        }
        if (!(mc.gui.screen() instanceof AbstractRecipeBookScreen<?>)) {
            ticks = 0;
            return;
        }
        int changes = mc.player.getInventory().getTimesChanged();
        // on opening, once a second, and shortly after the inventory changed (a craft, a pickup)
        if (ticks % REFRESH_TICKS == 0 || changes != seenChanges && ticks % 5 == 0) {
            seenChanges = changes;
            ClientPlayNetworking.send(new CraftPeekPayload(mc.player.containerMenu.containerId));
        }
        ticks++;
    }

    private static void forget() {
        containerId = -1;
        extras = Map.of();
    }

    public static void save() {
        CONFIG.get().fix();
        CONFIG.save();
        dirty = true;
        forget();
    }

    /** Adds the extras of this window; only on the client thread (singleplayer's server uses the same menu classes). */
    public static void account(int menuId, StackedItemContents contents) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || !mc.isSameThread() || menuId != containerId) return;
        extras.forEach((item, count) -> contents.accountStack(new ItemStack(item, count), count));
    }
}
