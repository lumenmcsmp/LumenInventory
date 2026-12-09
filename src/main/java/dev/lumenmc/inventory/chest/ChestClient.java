package dev.lumenmc.inventory.chest;

import com.mojang.blaze3d.platform.InputConstants;
import dev.lumenmc.inventory.client.UiButtons;
import dev.lumenmc.inventory.chest.data.ClientConfig;
import dev.lumenmc.inventory.chest.data.Lang;
import dev.lumenmc.inventory.chest.gui.ResultText;
import dev.lumenmc.inventory.chest.gui.ResultToast;
import dev.lumenmc.inventory.mixin.AbstractContainerScreenAccessor;
import dev.lumenmc.inventory.chest.net.ProgressPayload;
import dev.lumenmc.inventory.chest.net.RequestPayload;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

public final class ChestClient {
    private static final int BUTTON_SIZE = 20;

    private static KeyMapping runKey;
    private static KeyMapping panelKey;

    /** Last progress received from the server, for tests and the HUD message. */
    public static volatile ProgressPayload lastProgress;
    private static volatile long lastProgressAt;

    /**
     * A run is on only while the server keeps reporting (every half second or so). A last report of "moving" that is old, or from
     * another world, means the run ended without a final report (disconnect, server restart, crash): it must never keep the panel's
     * start button off for good.
     */
    public static boolean running() {
        return running(lastProgress, lastProgressAt, System.nanoTime());
    }

    static final long STALE_NANOS = 10_000_000_000L;

    /** Pure rule behind {@link #running()}. */
    public static boolean running(ProgressPayload last, long receivedAt, long now) {
        return last != null && last.state() < ProgressPayload.DONE && now - receivedAt < STALE_NANOS;
    }

    private static void forgetProgress() {
        lastProgress = null;
    }

    public static void init(KeyMapping.Category category) {
        ClientConfig.load();
        runKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.lumenchesttoshulker.run",
                InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), category));
        panelKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.lumenchesttoshulker.panel",
                InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), category));

        ClientPlayNetworking.registerGlobalReceiver(ProgressPayload.TYPE, (payload, context) ->
                context.client().execute(() -> showProgress(context.client(), payload)));

        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> forgetProgress());
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> forgetProgress());

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (panelKey.consumeClick()) {
                if (client.player != null) openPanel(client);
            }
            while (runKey.consumeClick()) sendRequest();
        });

        // Button outside the inventory window, left side, aligned with its top edge.
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (!(screen instanceof InventoryScreen)) return;
            SpriteIconButton button = SpriteIconButton.builder(Lang.t("button.tooltip"),
                            b -> sendRequest(), true)
                    .size(BUTTON_SIZE, BUTTON_SIZE)
                    .sprite(Identifier.fromNamespaceAndPath("lumeninventory", "organize"), 16, 16)
                    .build();
            button.setTooltip(Tooltip.create(Lang.t("button.tooltip")));
            // The window slides sideways when the recipe book opens, so the default spot is asked every frame.
            // The player can hide or drag it (Mod Menu, LumenUI, "Screen buttons").
            UiButtons.addStacked(screen, ChestModule.MOD_ID + ":organize", "lumenchesttoshulker.screen_button.organize",
                    button, () -> defaultPos(screen), () -> defaultPos(screen), 100);
        });
    }

    private static int[] defaultPos(Screen screen) {
        AbstractContainerScreenAccessor window = (AbstractContainerScreenAccessor) screen;
        return new int[]{Math.max(2, window.lumeninventory$leftPos() - BUTTON_SIZE - 2), window.lumeninventory$topPos()};
    }

    public static void sendRequest() {
        if (!ClientPlayNetworking.canSend(RequestPayload.TYPE)) return;
        ClientConfig p = ClientConfig.get();
        ClientPlayNetworking.send(new RequestPayload(p.mode.ordinal(), p.radius, p.mixOverflow,
                trim(p.include), trim(p.exclude)));
    }

    private static String trim(String s) {
        return s.length() > 500 ? s.substring(0, 500) : s;
    }

    /** The panel needs LumenUI; without it say so instead of crashing. */
    private static void openPanel(Minecraft client) {
        if (!net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("lumenui")) {
            client.player.sendOverlayMessage(dev.lumenmc.inventory.chest.data.Lang.t("need_lumenui"));
            return;
        }
        LibGate.openPanel(client, client.gui.screen());
    }

    private static void showProgress(Minecraft client, ProgressPayload p) {
        lastProgress = p;
        lastProgressAt = System.nanoTime();
        boolean finished = p.state() >= ProgressPayload.DONE;
        if (finished) {
            if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("lumenui")) {
                ResultToast.show(client, p);
            } else if (client.player != null && ClientConfig.get().showToast) {
                // no LumenUI: no toast, say it in the action bar instead
                client.gui.hud.setOverlayMessage(Component.literal(ResultText.message(p).replace('\n', ' ')), false);
            }
            return;
        }
        if (client.player != null && ClientConfig.get().showToast) {
            String key = p.state() == ProgressPayload.SCANNING ? "progress.scanning" : "progress.moving";
            client.gui.hud.setOverlayMessage(Lang.t(key, p.itemsMoved(), p.containersLeft()), false);
        }
    }
}
