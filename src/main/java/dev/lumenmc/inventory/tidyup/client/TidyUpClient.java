package dev.lumenmc.inventory.tidyup.client;

import dev.lumenmc.inventory.core.Shulkers;
import com.mojang.blaze3d.platform.InputConstants;
import dev.lumenmc.inventory.tidyup.TidyUpModule;
import dev.lumenmc.inventory.tidyup.client.gui.UiBridge;
import dev.lumenmc.inventory.tidyup.logic.MenuPolicy;
import dev.lumenmc.inventory.tidyup.logic.Op;
import dev.lumenmc.inventory.tidyup.logic.SlotScope;
import dev.lumenmc.inventory.tidyup.logic.SortOrder;
import dev.lumenmc.inventory.mixin.AbstractContainerScreenAccessor;
import dev.lumenmc.inventory.tidyup.net.OpRequest;
import dev.lumenmc.inventory.tidyup.net.OpResult;
import dev.lumenmc.inventory.tidyup.net.ServerInfo;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;

/** Keys, buttons and request sending. Heavy work is done by the server when it has the mod. */
public final class TidyUpClient {
    private static final int BTN = 14;
    private static KeyMapping sortKey, fillKey, restockKey, transferKey, optionsKey;
    private static AbstractContainerScreen<?> autoScreen;
    private static int autoTicks;
    private static ClickOperator running;

    public static void init(KeyMapping.Category cat) {
        ClientConfig.load();
        sortKey = key("sort", cat);
        fillKey = key("fill", cat);
        restockKey = key("restock", cat);
        transferKey = key("transfer", cat);
        optionsKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.lumentidyup.options",
                InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), cat));
        LockGuard.lockKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.lumentidyup.lock",
                InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), cat));
        LockGuard.bypassKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.lumentidyup.bypass",
                InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), cat));

        ClientPlayNetworking.registerGlobalReceiver(ServerInfo.TYPE, (p, ctx) -> ctx.client().execute(() -> ClientState.setInfo(p)));
        ClientPlayNetworking.registerGlobalReceiver(OpResult.TYPE, (p, ctx) -> ctx.client().execute(() -> onResult(ctx.client(), p)));
        ClientPlayConnectionEvents.JOIN.register((h, sender, c) -> LockStore.sync());
        ClientPlayConnectionEvents.DISCONNECT.register((h, c) -> { ClientState.reset(); ClientRanks.reset(); running = null; });

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            Screen screen = mc.gui.screen();
            while (sortKey.consumeClick()) fromKey(mc, screen, Op.SORT);
            while (fillKey.consumeClick()) fromKey(mc, screen, Op.STACK_FILL);
            while (restockKey.consumeClick()) fromKey(mc, screen, Op.RESTOCK);
            while (transferKey.consumeClick()) fromKey(mc, screen, Op.TRANSFER);
            while (optionsKey.consumeClick()) UiBridge.openOptions(screen);
            if (autoScreen != null && --autoTicks <= 0) {
                AbstractContainerScreen<?> a = autoScreen;
                autoScreen = null;
                if (mc.gui.screen() == a) perform(mc, a, Op.SORT, containerScope(), orderFor(0, 0, 0));
            }
            if (running != null) {
                if (!(screen instanceof AbstractContainerScreen<?>)) running = null;
                else {
                    running.tick(mc, ClientConfig.get().packetsPerTick);
                    if (running.isDone()) running = null;
                }
            }
        });

        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            if (!(screen instanceof AbstractContainerScreen<?> acs) || screen instanceof CreativeModeInventoryScreen) return;
            addLockSupport(mc, acs);
            if (!applies(mc, acs.getMenu())) return;
            if (policy(acs.getMenu()).autoSort && hasContainer(mc, acs.getMenu())) {
                autoScreen = acs;
                autoTicks = Math.max(1, ClientConfig.get().autoOpDelay);
            }
            if (ClientConfig.get().showButtons) addButtons(mc, acs);
            ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
                if (!ClientConfig.get().middleClickSort || event.button() != InputConstants.MOUSE_BUTTON_MIDDLE) return true;
                AbstractContainerScreenAccessor win = (AbstractContainerScreenAccessor) acs;
                Slot hovered = win.lumeninventory$hoveredSlot();
                int side;
                if (hovered != null && !hovered.isFake() && hovered.isActive()) {
                    side = sideOf(mc, hovered);
                } else {
                    // not over a slot: anywhere inside the window sorts the container (or, without one, the inventory)
                    double mx = event.x(), my = event.y();
                    boolean inside = mx >= win.lumeninventory$leftPos() && mx <= win.lumeninventory$leftPos() + win.lumeninventory$imageWidth()
                            && my >= win.lumeninventory$topPos() && my <= win.lumeninventory$topPos() + win.lumeninventory$imageHeight();
                    if (!inside) return true;
                    side = hasContainer(mc, acs.getMenu()) ? containerScope() : playerScope();
                }
                perform(mc, acs, Op.SORT, side, orderFor(event.modifiers() & 1, event.modifiers() & 2, event.modifiers() & 4));
                return false;
            });
        });
    }

    /** Hold the lock key and left-click one of your slots to lock/unlock it; locked slots get a red overlay. */
    private static void addLockSupport(Minecraft mc, AbstractContainerScreen<?> acs) {
        ScreenMouseEvents.allowMouseClick(acs).register((s, event) -> {
            if (event.button() != InputConstants.MOUSE_BUTTON_LEFT || !LockGuard.down(LockGuard.lockKey)) return true;
            Slot hovered = ((AbstractContainerScreenAccessor) acs).lumeninventory$hoveredSlot();
            if (hovered == null) return true;
            if (hovered.container != mc.player.getInventory()) {
                // container slot: toggle "ignored by LumenInventory" in this menu's policy
                MenuPolicy pol = ClientConfig.get().policies.computeIfAbsent(acs.getMenu().getClass().getName(), k -> new MenuPolicy());
                if (!pol.ignoredSlots.remove(hovered.index)) pol.ignoredSlots.add(hovered.index);
                ClientConfig.save();
                return false;
            }
            LockStore.toggle(hovered.getContainerSlot());
            return false; // swallow so the item is not picked up
        });
    }

    /** Draws the lock marks. Called by {@link dev.lumenmc.inventory.mixin.AbstractContainerScreenMixin} before the carried item
     *  and the tooltip, so item previews (e.g. Easy Shulker Boxes) end up above the marks, not below them. */
    public static void drawLocks(Minecraft mc, AbstractContainerScreen<?> acs, net.minecraft.client.gui.GuiGraphicsExtractor g) {
        if (mc.player == null) return;
        AbstractContainerScreenAccessor win = (AbstractContainerScreenAccessor) acs;
        MenuPolicy pol = policy(acs.getMenu());
        for (Slot slot : acs.getMenu().slots) {
            int x = win.lumeninventory$leftPos() + slot.x, y = win.lumeninventory$topPos() + slot.y;
            if (slot.container != mc.player.getInventory()) {
                if (pol.ignoredSlots.contains(slot.index)) { // ignored by LumenTidyUp: the same padlock, in blue
                    drawPadlock(g, x, y, 0xFF4090D0, LockMark.scale(ClientConfig.get().lockMarkRadius));
                }
                continue;
            }
            if (!LockStore.isLocked(slot.getContainerSlot())) continue;
            ClientConfig cc = ClientConfig.get();
            int mark = LockMark.argb(cc.lockMarkColor, cc.lockMarkOpacity);
            if (slot.hasItem()) {
                if (cc.lockTintSlot) g.fill(x, y, x + 16, y + 16, (mark & 0x00FFFFFF) | ((((mark >>> 24) * 2 / 5) & 0xFF) << 24));
                drawPadlock(g, x, y, mark, LockMark.scale(cc.lockMarkRadius));
            } else {
                g.outline(x, y, 16, 16, (mark & 0x00FFFFFF) | ((((mark >>> 24) * 2 / 3) & 0xFF) << 24)); // reserved, empty
            }
        }
    }

    /** The padlock icon inside a slot's top-right corner; {@code color} is ARGB, the outline keeps its alpha. */
    private static void drawPadlock(net.minecraft.client.gui.GuiGraphicsExtractor g, int x, int y, int color, int sc) {
        int ox = x + 16 - LockMark.ICON_W * sc + (sc > 1 ? 1 : 0), oy = y - (sc > 1 ? 1 : 0);
        int dark = (color & 0xFF000000) | 0x101010;
        for (int row = 0; row < LockMark.ICON_H; row++) {
            String line = LockMark.ICON[row];
            for (int col = 0; col < LockMark.ICON_W; col++) {
                char c = line.charAt(col);
                if (c == '.') continue;
                g.fill(ox + col * sc, oy + row * sc, ox + (col + 1) * sc, oy + (row + 1) * sc, c == 'O' ? dark : color);
            }
        }
    }

    private static KeyMapping key(String name, KeyMapping.Category cat) {
        return KeyMappingHelper.registerKeyMapping(new KeyMapping("key.lumentidyup." + name,
                InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), cat));
    }

    /** Menus where LumenTidyUp must stay out of the way (client-side policy list). */
    private static boolean applies(Minecraft mc, AbstractContainerMenu menu) {
        return !policy(menu).isBlocked();
    }

    static MenuPolicy policy(AbstractContainerMenu menu) {
        return ClientConfig.get().policyFor(menu.getClass().getName());
    }

    private static boolean hasContainer(Minecraft mc, AbstractContainerMenu menu) {
        return !SlotScope.split(menu, mc.player.getInventory(), 2, 0L, List.of()).other().isEmpty();
    }

    private static SortOrder orderFor(int shift, int ctrl, int alt) {
        ClientConfig c = ClientConfig.get();
        if (shift != 0) return c.shiftSortOrder;
        if (ctrl != 0) return c.ctrlSortOrder;
        if (alt != 0) return c.altSortOrder;
        return c.sortOrder;
    }

    /** 0 = container side, 1/2 = player side (2 includes the hotbar). */
    private static int sideOf(Minecraft mc, Slot slot) {
        return slot.container == mc.player.getInventory() ? playerScope() : containerScope();
    }

    /** Container side as source; with "include hotbar" the hotbar also receives items. */
    private static int containerScope() { return ClientConfig.get().includeHotbar ? 3 : 0; }

    private static int playerScope() { return ClientConfig.get().includeHotbar ? 2 : 1; }

    private static void fromKey(Minecraft mc, Screen screen, Op op) {
        if (!(screen instanceof AbstractContainerScreen<?> acs) || mc.player == null || !applies(mc, acs.getMenu())) return;
        Slot hovered = ((AbstractContainerScreenAccessor) acs).lumeninventory$hoveredSlot();
        int side = hovered != null ? sideOf(mc, hovered) : playerScope();
        SortOrder order = orderFor(mc.hasShiftDown() ? 1 : 0, mc.hasControlDown() ? 1 : 0,
                InputConstants.isKeyDown(InputConstants.KEY_LALT) ? 1 : 0);
        perform(mc, acs, op, side, order);
    }

    /** Sends one request (fast path) or starts the click fallback. */
    public static void perform(Minecraft mc, AbstractContainerScreen<?> screen, Op op, int scope, SortOrder order) {
        AbstractContainerMenu menu = screen.getMenu();
        ClientConfig cfg = ClientConfig.get();
        MenuPolicy pol = policy(menu);
        if (!pol.keyAllowed(op)) return;
        List<Integer> ignored = new ArrayList<>(pol.ignoredSlots);
        if (ClientState.fastPath()) {
            ClientPlayNetworking.send(new OpRequest(menu.containerId, op.id, scope, order.id, LockStore.mask(),
                    ignored, cfg.startOverrideItems, cfg.endOverrideItems, cfg.customRules,
                    cfg.useShulkers, cfg.shulkerExcludeUniform, cfg.sortInsideShulkers, cfg.unloadShulkers));
            return;
        }
        if (!cfg.useClientFallback) {
            UiBridge.notify(mc, Component.translatable("lumentidyup.no_server"), true);
            return;
        }
        if (running != null || !menu.getCarried().isEmpty()) return;
        SlotScope.Split split = SlotScope.split(menu, mc.player.getInventory(), scope, LockStore.mask(), ignored);
        List<Slot> src = split.source(scope), dst = split.target(scope);
        if (src.isEmpty()) return;
        running = new ClickOperator(menu, op, src, dst, order);
    }

    private static void onResult(Minecraft mc, OpResult r) {
        if (mc.player == null) return;
        String key = switch (r.status()) {
            case 0 -> null;
            case 1 -> "lumentidyup.nothing";
            case 2 -> "lumentidyup.refused";
            default -> "lumentidyup.failed";
        };
        if (key != null) UiBridge.notify(mc, Component.translatable(key), r.status() >= 2);
    }

    private static void addButtons(Minecraft mc, AbstractContainerScreen<?> screen) {
        boolean hasContainer = hasContainer(mc, screen.getMenu());
        MenuPolicy pol = policy(screen.getMenu());
        if (hasContainer) {
            addContainerGrid(mc, screen, pol);
            if (dev.lumenmc.inventory.tidyup.compat.BackpackCompat.isBackpackMenu(screen.getMenu()) && pol.buttonShown(Op.SORT)) {
                // the backpack window is tall and its strip can sit far from the storage: a sort button on the window's top edge
                Button top = Button.builder(Component.literal("S"), btn -> perform(mc, screen, Op.SORT, containerScope(), currentOrder(mc)))
                        .size(ButtonLayout.WIDTH, ButtonLayout.HEIGHT).tooltip(UiBridge.tooltip("lumentidyup.button.sort", Op.SORT)).build();
                UiBridge.addButton(screen, "lumentidyup:sort_top", "lumentidyup.screen_button.sort_top", top, () -> {
                    AbstractContainerScreenAccessor win = (AbstractContainerScreenAccessor) screen;
                    ClientConfig c = ClientConfig.get();
                    int sw = Minecraft.getInstance().getWindow().getGuiScaledWidth();
                    int x = Math.max(0, Math.min(win.lumeninventory$leftPos() + win.lumeninventory$imageWidth() - ButtonLayout.WIDTH, sw - ButtonLayout.WIDTH));
                    int y = Math.max(0, win.lumeninventory$topPos() - ButtonLayout.HEIGHT - 2);
                    return new int[]{x + offX(screen, c), y + offY(screen, c)};
                });
            }
            return;
        }
        boolean sort = pol.buttonShown(Op.SORT), gear = ClientConfig.get().showSettingsButton;
        int count = (sort ? 1 : 0) + (gear ? 1 : 0);
        int length = count * (BTN + ButtonLayout.GAP) - ButtonLayout.GAP;
        if (sort) {
            Button b = Button.builder(Component.literal("S"), btn -> perform(mc, screen, Op.SORT, playerScope(), currentOrder(mc)))
                    .size(BTN, BTN).tooltip(UiBridge.tooltip("lumentidyup.button.sort", Op.SORT)).build();
            UiBridge.addButton(screen, "lumentidyup:sort", "lumentidyup.screen_button.sort", b, slotPos(screen, 0, length, BTN, BTN));
        }
        if (gear) addGear(screen, slotPos(screen, (count - 1) * (BTN + ButtonLayout.GAP), length, BTN, BTN));
    }

    private record Spot(Button button, String name, int row, int col) {}

    /**
     * With a container open: sort and settings, then what brings items to the inventory (down arrow F/R/T), then what sends
     * them to the container (up arrow F/R/T), then, further apart, inventory into shulkers. GRID shows one row per group at
     * the container's top-left; any other corner shows one strip with the same gaps.
     */
    private static void addContainerGrid(Minecraft mc, AbstractContainerScreen<?> screen, MenuPolicy pol) {
        boolean grid = ClientConfig.get().buttonCorner == ClientConfig.ButtonCorner.GRID;
        List<Spot> spots = new ArrayList<>();
        if (pol.buttonShown(Op.SORT)) {
            Button b = Button.builder(Component.literal("S"), btn -> perform(mc, screen, Op.SORT, containerScope(), currentOrder(mc)))
                    .size(ButtonLayout.WIDTH, ButtonLayout.HEIGHT).tooltip(UiBridge.tooltip("lumentidyup.button.sort", Op.SORT)).build();
            spots.add(new Spot(b, "sort", 0, 0));
        }
        if (ClientConfig.get().showSettingsButton) spots.add(new Spot(null, "policy", 0, 1));
        Op[] moves = {Op.STACK_FILL, Op.RESTOCK, Op.TRANSFER};
        String[] letters = {"F", "R", "T"};
        for (int row = 1; row <= 2; row++) {
            boolean down = row == 1;
            for (int i = 0; i < moves.length; i++) {
                Op op = moves[i];
                if (!pol.buttonShown(op)) continue;
                String name = op.name().toLowerCase();
                String tip = "lumentidyup.button." + (op == Op.STACK_FILL ? "fill" : name);
                Button b = Button.builder(Component.literal((down ? "\u2193" : "\u2191") + letters[i]),
                                btn -> perform(mc, screen, op, down ? containerScope() : playerScope(), currentOrder(mc)))
                        .size(ButtonLayout.WIDTH, ButtonLayout.HEIGHT).tooltip(UiBridge.tooltip(down ? tip + "_down" : tip, op)).build();
                spots.add(new Spot(b, down ? name + "_down" : name, row, i));
            }
        }
        if (pol.buttonShown(Op.TO_SHULKERS) && hasShulkers(screen.getMenu())) {
            Button b = Button.builder(Component.literal("\u2191\u25A3"), btn -> perform(mc, screen, Op.TO_SHULKERS, playerScope(), currentOrder(mc)))
                    .size(ButtonLayout.WIDTH, ButtonLayout.HEIGHT).tooltip(UiBridge.tooltip("lumentidyup.button.to_shulkers", Op.TO_SHULKERS)).build();
            spots.add(new Spot(b, "to_shulkers", 3, 0));
        }
        int[] sizes = new int[ButtonLayout.GROUPS];
        for (Spot s : spots) sizes[s.row()]++;
        for (int i = 0; i < spots.size(); i++) {
            Spot s = spots.get(i);
            int index = i;
            // the strip depends on its direction, which can change while the screen is open
            java.util.function.Supplier<int[]> pos = grid ? cell(screen, s.row(), s.col()) : () -> {
                int size = ClientConfig.get().buttonsHorizontal ? ButtonLayout.WIDTH : ButtonLayout.HEIGHT;
                int[] strip = ButtonLayout.strip(sizes, size + ButtonLayout.GAP);
                return slotPos(screen, strip[index], strip[strip.length - 1], ButtonLayout.WIDTH, ButtonLayout.HEIGHT).get();
            };
            if (s.button() == null) addGear(screen, pos);
            else UiBridge.addButton(screen, "lumentidyup:" + s.name(), "lumentidyup.screen_button." + s.name(), s.button(), pos);
        }
    }

    private static boolean hasShulkers(AbstractContainerMenu menu) {
        Minecraft mc = Minecraft.getInstance();
        for (Slot s : SlotScope.split(menu, mc.player.getInventory(), 2, 0L, List.of()).other())
            if (dev.lumenmc.inventory.core.Shulkers.isShulker(s.getItem())) return true;
        return false;
    }

    /** Extra shift of the buttons; backpack windows have their own on top (their addon toggles sit in the corner). */
    private static int offX(Screen screen, ClientConfig c) {
        return c.buttonOffsetX + (isBackpack(screen) ? c.backpackButtonOffsetX : 0);
    }

    private static int offY(Screen screen, ClientConfig c) {
        return c.buttonOffsetY + (isBackpack(screen) ? c.backpackButtonOffsetY : 0);
    }

    private static boolean isBackpack(Screen screen) {
        return screen instanceof AbstractContainerScreen<?> a && dev.lumenmc.inventory.tidyup.compat.BackpackCompat.isBackpackMenu(a.getMenu());
    }

    private static java.util.function.Supplier<int[]> cell(Screen screen, int row, int col) {
        return () -> {
            AbstractContainerScreenAccessor win = (AbstractContainerScreenAccessor) screen;
            ClientConfig c = ClientConfig.get();
            int[] p = ButtonLayout.cell(win.lumeninventory$leftPos(), win.lumeninventory$topPos(), row, col);
            return new int[]{p[0] + offX(screen, c), p[1] + offY(screen, c)};
        };
    }

    private static SortOrder currentOrder(Minecraft mc) {
        return orderFor(mc.hasShiftDown() ? 1 : 0, mc.hasControlDown() ? 1 : 0,
                InputConstants.isKeyDown(InputConstants.KEY_LALT) ? 1 : 0);
    }

    /** Gear: per-menu policy editor (which buttons, ignored slots, auto-sort). */
    private static void addGear(Screen screen, java.util.function.Supplier<int[]> pos) {
        AbstractContainerScreen<?> acs = (AbstractContainerScreen<?>) screen;
        Button gear = Button.builder(Component.literal("\u2699"), btn ->
                        UiBridge.openPolicy(screen, acs.getMenu().getClass().getName(), screen.getTitle()))
                .size(BTN, BTN).tooltip(Tooltip.create(Component.translatable("lumentidyup.button.policy"))).build();
        UiBridge.addButton(screen, "lumentidyup:policy", "lumentidyup.screen_button.policy", gear, pos);
    }

    /**
     * Strip of buttons hugging the configured corner (default bottom-right) just outside the window edge,
     * following it every frame. Right/left corners stack vertically (or run horizontally below/above the
     * window when "horizontal buttons" is on); bottom corners grow upward so the first button is topmost.
     */
    private static java.util.function.Supplier<int[]> slotPos(Screen screen, int offset, int length, int bw, int bh) {
        return () -> {
            AbstractContainerScreenAccessor win = (AbstractContainerScreenAccessor) screen;
            ClientConfig c = ClientConfig.get();
            int left = win.lumeninventory$leftPos(), top = win.lumeninventory$topPos();
            int right = left + win.lumeninventory$imageWidth(), bottom = top + win.lumeninventory$imageHeight();
            ClientConfig.ButtonCorner corner = c.buttonCorner == ClientConfig.ButtonCorner.GRID ? ClientConfig.ButtonCorner.BOTTOM_RIGHT : c.buttonCorner;
            boolean isRight = corner == ClientConfig.ButtonCorner.TOP_RIGHT || corner == ClientConfig.ButtonCorner.BOTTOM_RIGHT;
            boolean isBottom = corner == ClientConfig.ButtonCorner.BOTTOM_RIGHT || corner == ClientConfig.ButtonCorner.BOTTOM_LEFT;
            int sw = Minecraft.getInstance().getWindow().getGuiScaledWidth(), sh = Minecraft.getInstance().getWindow().getGuiScaledHeight();
            int x, y;
            if (c.buttonsHorizontal) {
                // row just outside the top/bottom edge, flush with the chosen side; the whole row stays on screen
                int startX = isRight ? right - length : left;
                startX = Math.max(0, Math.min(startX, sw - length));
                x = startX + offset;
                y = Math.max(0, Math.min(isBottom ? bottom + 2 : top - bh - 2, sh - bh));
            } else {
                int startY = isBottom ? bottom - length : top;
                startY = Math.max(0, Math.min(startY, sh - length));
                y = startY + offset;
                x = Math.max(0, Math.min(isRight ? right + 2 : left - bw - 2, sw - bw));
            }
            return new int[]{x + offX(screen, c), y + offY(screen, c)};
        };
    }
}
