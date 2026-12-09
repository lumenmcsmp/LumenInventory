package dev.lumenmc.inventory.tracker.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.lumenmc.inventory.client.UiButtons;
import dev.lumenmc.inventory.mixin.AbstractContainerScreenAccessor;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.network.chat.Component;

/**
 * The chest search: client only, works on any server. One key (unbound) and a button on container screens. The search screen
 * needs LumenUI; without it containers are still remembered, and the key and button say what is missing.
 */
public final class TrackerClient {
    private static KeyMapping openKey;

    private TrackerClient() {}

    public static void init(KeyMapping.Category category) {
        ClientConfig.load();
        Capture.register();
        openKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.lumenchesttracker.open",
                InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), category));

        ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> {
            Capture.reset();
            Tracker.join(mc);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> {
            Tracker.save();
            Tracker.leave();
            Capture.reset();
            Highlights.clear();
        });
        LevelRenderEvents.BEFORE_GIZMOS.register(ctx -> Highlights.draw());
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (openKey.consumeClick()) {
                if (ClientConfig.get().enabled && mc.level != null && mc.gui.screen() == null) open(mc, null);
            }
            Capture.tick(mc);
        });

        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            if (!(screen instanceof AbstractContainerScreen<?> acs) || screen instanceof CreativeModeInventoryScreen) return;
            ClientConfig c = ClientConfig.get();
            if (!c.enabled || !c.showButton || mc.level == null) return;
            Button b = Button.builder(Component.translatable("lumenchesttracker.button"), x -> open(mc, screen)).size(44, 16).build();
            b.setTooltip(Tooltip.create(openKey.isUnbound() ? Component.translatable("lumenchesttracker.button.tip")
                    : Component.translatable("lumenchesttracker.button.tip_key", openKey.getTranslatedKeyMessage())));
            UiButtons.add(screen, "lumenchesttracker:search", "lumenchesttracker.button.name", b, () -> {
                AbstractContainerScreenAccessor a = (AbstractContainerScreenAccessor) acs;
                return new int[] {a.lumeninventory$leftPos() + a.lumeninventory$imageWidth() - 44, a.lumeninventory$topPos() - 18};
            });
        });
    }

    private static void open(Minecraft mc, Screen parent) {
        if (FabricLoader.getInstance().isModLoaded("lumenui")) LibGate.openSearch(mc, parent);
        else if (mc.player != null) mc.player.sendOverlayMessage(Component.translatable("lumenchesttracker.needs_lumenui"));
    }
}
