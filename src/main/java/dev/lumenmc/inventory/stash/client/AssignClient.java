package dev.lumenmc.inventory.stash.client;

import dev.lumenmc.inventory.LumenInventory;
import dev.lumenmc.inventory.client.UiButtons;
import dev.lumenmc.inventory.mixin.AbstractContainerScreenAccessor;
import dev.lumenmc.inventory.stash.StashModule;
import dev.lumenmc.inventory.stash.assign.Assignments;
import dev.lumenmc.inventory.stash.net.AssignEdit;
import dev.lumenmc.inventory.stash.net.AssignLabels;
import dev.lumenmc.inventory.stash.net.AssignState;
import dev.lumenmc.inventory.stash.net.RuleData;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The assign button and the icon on chest windows, and what the client knows about assigned chests. */
public final class AssignClient {
    private static AssignState window;
    private static Screen decorated;
    private static final Map<String, AssignLabels.Label> LABELS = new HashMap<>();

    private AssignClient() {}

    static void init() {
        ClientPlayNetworking.registerGlobalReceiver(AssignState.TYPE, (payload, context) -> context.client().execute(() -> {
            if (payload.containerId() < 0) {
                if (lumenUi()) LibGate.assignState(context.client(), payload);
                return;
            }
            window = payload;
            if (context.client().gui.screen() instanceof AbstractContainerScreen<?> open
                    && open.getMenu().containerId == payload.containerId()) decorate(open);
        }));
        ClientPlayNetworking.registerGlobalReceiver(AssignLabels.TYPE, (payload, context) -> context.client().execute(() -> {
            LABELS.clear();
            for (AssignLabels.Label l : payload.labels()) LABELS.put(key(l.dim(), l.pos()), l);
        }));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            window = null;
            decorated = null;
            LABELS.clear();
        });
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (window != null && screen instanceof AbstractContainerScreen<?> cs && cs.getMenu().containerId == window.containerId()) {
                decorated = null; // a resize rebuilds the widgets
                decorate(cs);
            }
        });
    }

    private static boolean lumenUi() {
        return FabricLoader.getInstance().isModLoaded("lumenui");
    }

    private static String key(String dim, BlockPos pos) {
        return dim + "|" + pos.getX() + "," + pos.getY() + "," + pos.getZ();
    }

    /** The name of an assigned chest (global, or your own), or "". */
    public static String nameAt(String dim, int x, int y, int z) {
        AssignLabels.Label l = LABELS.get(key(dim, new BlockPos(x, y, z)));
        if (l == null) return "";
        return !l.name().isEmpty() ? l.name() : stack(l.icon()).isEmpty() ? "" : stack(l.icon()).getHoverName().getString();
    }

    public static ItemStack stack(String id) {
        Identifier i = id.isEmpty() ? null : Identifier.tryParse(id);
        return new ItemStack(i == null ? Items.AIR : BuiltInRegistries.ITEM.getValue(i));
    }

    public static void edit(BlockPos pos, boolean global, Assignments.Op op, String value) {
        if (ClientPlayNetworking.canSend(AssignEdit.TYPE)) ClientPlayNetworking.send(new AssignEdit(pos, global, op.ordinal(), value));
    }

    private static void decorate(AbstractContainerScreen<?> screen) {
        AbstractContainerScreenAccessor win = (AbstractContainerScreenAccessor) screen;
        ScreenEvents.afterExtract(screen).register((s, g, mx, my, dt) -> {
            AssignState state = window;
            if (state == null || state.containerId() != screen.getMenu().containerId) return;
            RuleData own = state.personal(), global = state.global();
            ItemStack icon = stack(!own.icon().isEmpty() ? own.icon() : global.icon());
            String name = !own.name().isEmpty() ? own.name() : global.name();
            int left = win.lumeninventory$leftPos();
            int top = win.lumeninventory$topPos() - 18;
            // top left: the top right corner above the window belongs to the "Find" button
            if (!icon.isEmpty()) g.fakeItem(icon, left, top);
            if (!name.isEmpty()) {
                var font = Minecraft.getInstance().font;
                int x = left + (icon.isEmpty() ? 2 : 20);
                String shown = AssignLabel.fit(name, AssignLabel.room(left, win.lumeninventory$imageWidth(), x), font::width);
                g.text(font, Component.literal(shown), x, top + 5, 0xFFFFFFFF, true);
            }
        });
        if (decorated == screen || !lumenUi()) return;
        decorated = screen;
        Component tip = Component.translatable("lumenstashrange.button.assign");
        SpriteIconButton button = SpriteIconButton.builder(tip, b -> {
            AssignState state = window;
            Minecraft mc = Minecraft.getInstance();
            if (state == null || mc.player == null) return;
            mc.player.closeContainer();
            LibGate.openAssign(mc, state);
        }, true).size(20, 20).sprite(Identifier.fromNamespaceAndPath(LumenInventory.ID, "assign"), 16, 16).build();
        button.setTooltip(Tooltip.create(tip));
        UiButtons.addStacked(screen, StashModule.MOD_ID + ":assign", "lumenstashrange.screen_button.assign", button,
                () -> new int[]{Math.max(2, win.lumeninventory$leftPos() - 22), win.lumeninventory$topPos()},
                () -> new int[]{Math.max(2, win.lumeninventory$leftPos() - 22), win.lumeninventory$topPos() + 22}, 110);
    }
}
