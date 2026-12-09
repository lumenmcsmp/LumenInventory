package dev.lumenmc.inventory.stash.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.lumenmc.inventory.LumenInventory;
import dev.lumenmc.inventory.client.UiButtons;
import dev.lumenmc.inventory.stash.StashModule;
import dev.lumenmc.inventory.stash.net.UnloadAllowed;
import dev.lumenmc.inventory.stash.logic.StashService;
import dev.lumenmc.inventory.mixin.AbstractContainerScreenAccessor;
import dev.lumenmc.inventory.stash.net.StashInfo;
import dev.lumenmc.inventory.stash.net.StashPrefsPayload;
import dev.lumenmc.inventory.stash.net.StashRequest;
import dev.lumenmc.inventory.stash.net.StashResult;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Keys, locked-slot marking and the flying-item effect. All decisions come from the server. */
public final class StashClient {
    private static final int ALT = 4; // GLFW_MOD_ALT
    private static final int FLIGHT_TICKS = 10;
    private static final int BUTTON_SIZE = 20;

    private static KeyMapping stackKey;
    private static KeyMapping restockKey;
    private static KeyMapping panelKey;
    private static final List<Flight> FLIGHTS = new ArrayList<>();

    private static final class Flight {
        final Vec3 from;
        final Vec3 to;
        int age;

        Flight(Vec3 from, Vec3 to) {
            this.from = from;
            this.to = to;
        }
    }

    public static void init(KeyMapping.Category category) {
        ClientConfig.load();
        AssignClient.init();
        stackKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.lumenstashrange.stack",
                InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), category));
        restockKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.lumenstashrange.restock",
                InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), category));

        panelKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.lumenstashrange.panel",
                InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), category));

        ClientPlayNetworking.registerGlobalReceiver(StashInfo.TYPE, (payload, context) ->
                context.client().execute(() -> ClientState.setInfo(payload)));
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> sendPrefs());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ClientState.reset());
        ClientPlayNetworking.registerGlobalReceiver(StashResult.TYPE, (payload, context) ->
                context.client().execute(() -> onResult(context.client(), payload)));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (stackKey.consumeClick()) request(StashService.STACK);
            while (restockKey.consumeClick()) request(StashService.RESTOCK);
            while (panelKey.consumeClick()) {
                if (client.player != null) openPanel(client, client.gui.screen());
            }
            tickFlights(client);
        });

        ClientPlayNetworking.registerGlobalReceiver(UnloadAllowed.TYPE, (payload, context) -> context.client().execute(() -> {
            ClientState.setUnloadable(payload.containerId());
            // the window opened before this arrived: add the button to it now
            if (context.client().gui.screen() instanceof AbstractContainerScreen<?> open
                    && open.getMenu().containerId == payload.containerId()) addUnloadButton(open);
        }));

        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen instanceof AbstractContainerScreen<?> cs && cs.getMenu().containerId == ClientState.unloadable()
                    && ClientState.unloadable() > 0) {
                addUnloadButton(screen);
                return;
            }
            if (!(screen instanceof InventoryScreen invScreen)) return;
            addInventoryButtons(client, screen);
            // Alt+click locks a slot (the marks are drawn by the sorting module)
            ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
                if ((event.modifiers() & ALT) == 0 || !event.isLeft()) return true;
                Slot hovered = ((AbstractContainerScreenAccessor) invScreen).lumeninventory$hoveredSlot();
                if (hovered == null || !(hovered.container instanceof Inventory)) return true;
                return !ClientConfig.get().toggleLock(hovered.getContainerSlot()); // swallow so the item is not picked up
            });
        });
    }

    /** The panel needs LumenUI; without it say so instead of crashing. */
    private static void openPanel(Minecraft client, Screen from) {
        if (!net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("lumenui")) {
            if (client.player != null) client.player.sendOverlayMessage(
                    Component.translatable("lumenstashrange.need_lumenui"));
            return;
        }
        LibGate.openPanel(client, from);
    }

    private static SpriteIconButton iconButton(String sprite, Component tooltip, Button.OnPress action) {
        SpriteIconButton b = SpriteIconButton.builder(tooltip, action, true).size(BUTTON_SIZE, BUTTON_SIZE)
                .sprite(Identifier.fromNamespaceAndPath(LumenInventory.ID, sprite), 16, 16).build();
        b.setTooltip(Tooltip.create(tooltip));
        return b;
    }

    /** Three icon buttons (quick stack, restock, panel) to the left of the inventory window, following it each frame. */
    private static void addInventoryButtons(Minecraft client, Screen screen) {
        SpriteIconButton stack = iconButton("stack", tip("lumenstashrange.button.stack", stackKey), b -> request(StashService.STACK));
        SpriteIconButton restock = iconButton("restock", tip("lumenstashrange.button.restock", restockKey), b -> request(StashService.RESTOCK));
        SpriteIconButton panel = iconButton("panel", tip("lumenstashrange.button.panel", panelKey),
                b -> openPanel(client, screen));
        // The player can hide or drag each one (Mod Menu, LumenUI, "Screen buttons").
        addButton(screen, "stack", stack, 0);
        addButton(screen, "restock", restock, 1);
        if (ClientConfig.get().showPanelButton) addButton(screen, "panel", panel, 2);
    }

    /** Placed chest, barrel or shulker box: a button left of the window, level with its top. Hidden by default with LumenUI. */
    private static void addUnloadButton(Screen screen) {
        SpriteIconButton unload = iconButton("unload", Component.translatable("lumenstashrange.button.unload"), b -> sendUnload());
        String id = StashModule.MOD_ID + ":unload";
        ClientConfig config = ClientConfig.get();
        if (!config.unloadButtonSeeded && net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("lumenui")) {
            config.unloadButtonSeeded = true;
            ClientConfig.save();
            UiButtons.hideUnlessChosen(id);
        }
        java.util.function.Supplier<int[]> top = () -> {
            AbstractContainerScreenAccessor win = (AbstractContainerScreenAccessor) screen;
            return new int[]{Math.max(2, win.lumeninventory$leftPos() - BUTTON_SIZE - 2), win.lumeninventory$topPos()};
        };
        UiButtons.addStacked(screen, id, "lumenstashrange.screen_button.unload", unload, top, top, 100);
    }

    /** Tells a server with the mod where this player's quick stack takes from. */
    public static void sendPrefs() {
        if (ClientConfig.get().sendsPrefs() && ClientPlayNetworking.canSend(StashPrefsPayload.TYPE))
            ClientPlayNetworking.send(new StashPrefsPayload(ClientConfig.get().stackBackpack, ClientConfig.get().stackInventoryShulkers));
    }

    public static void sendUnload() {
        if (ClientPlayNetworking.canSend(dev.lumenmc.inventory.stash.net.UnloadRequest.TYPE))
            ClientPlayNetworking.send(new dev.lumenmc.inventory.stash.net.UnloadRequest(ClientConfig.get().lockedMask()));
    }

    private static void addButton(Screen screen, String id, SpriteIconButton button, int index) {
        UiButtons.add(screen, StashModule.MOD_ID + ":" + id, "lumenstashrange.screen_button." + id, button,
                () -> defaultPos(screen, index));
    }

    private static Component tip(String key, KeyMapping mapping) {
        Component range = ClientState.info() == null ? Component.empty()
                : Component.translatable("lumenstashrange.button.range", ClientState.info().range());
        return Component.translatable(key, mapping.getTranslatedKeyMessage()).append(range);
    }

    /** Stacked bottom-up from the window's bottom edge, level with the left side, like ChestToShulker's button. */
    private static int[] defaultPos(Screen screen, int index) {
        AbstractContainerScreenAccessor win = (AbstractContainerScreenAccessor) screen;
        return new int[]{Math.max(2, win.lumeninventory$leftPos() - BUTTON_SIZE - 2),
                win.lumeninventory$topPos() + win.lumeninventory$imageHeight() - BUTTON_SIZE - index * (BUTTON_SIZE + 2)};
    }

    /** Sends a quick stack or restock request for the saved locked slots. */
    public static void request(int mode) {
        send(mode);
    }

    private static void send(int mode) {
        if (!ClientPlayNetworking.canSend(StashRequest.TYPE)) {
            Minecraft.getInstance().gui.hud.getChat().addClientSystemMessage(
                    Component.translatable("lumenstashrange.no_server"));
            return;
        }
        ClientPlayNetworking.send(new StashRequest(mode, ClientConfig.get().lockedMask(), ""));
    }

    private static void onResult(Minecraft client, StashResult r) {
        ClientState.setResult(r);
        if (client.player == null || client.level == null || r.itemsMoved() == 0) return;
        ClientConfig config = ClientConfig.get();
        if (config.sound) client.level.playLocalSound(client.player, SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.4f, 1.3f);
        if (!config.animation) return;
        Vec3 from = client.player.getEyePosition().subtract(0, 0.3, 0);
        for (BlockPos pos : r.touched()) {
            boolean stacking = r.mode() == StashService.STACK;
            Vec3 chest = Vec3.atCenterOf(pos);
            FLIGHTS.add(stacking ? new Flight(from, chest) : new Flight(chest, from));
        }
    }

    private static void tickFlights(Minecraft client) {
        if (client.level == null) {
            FLIGHTS.clear();
            return;
        }
        FLIGHTS.removeIf(f -> {
            double t = (double) f.age / FLIGHT_TICKS;
            Vec3 p = f.from.lerp(f.to, t);
            client.level.addParticle(ParticleTypes.END_ROD, p.x, p.y, p.z, 0, 0, 0);
            return ++f.age > FLIGHT_TICKS;
        });
    }
}
