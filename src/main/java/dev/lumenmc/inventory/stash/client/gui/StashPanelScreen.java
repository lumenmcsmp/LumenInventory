package dev.lumenmc.inventory.stash.client.gui;

import dev.lumenmc.inventory.stash.StashModule;
import dev.lumenmc.inventory.stash.client.ClientConfig;
import dev.lumenmc.inventory.stash.client.ClientState;
import dev.lumenmc.inventory.stash.client.StashClient;
import dev.lumenmc.inventory.stash.logic.StashService;
import dev.lumenmc.inventory.stash.net.StashInfo;
import dev.lumenmc.ui.layout.UiLayout;
import dev.lumenmc.ui.screen.LumenScreen;
import dev.lumenmc.ui.theme.Palette;
import dev.lumenmc.ui.widget.Widgets;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** Panel opened with the panel key or the inventory button: run actions, lock slots, see the server's limits. */
public class StashPanelScreen extends LumenScreen {
    private static final int CELL = 18;
    private static final int HOTBAR_GAP = 4;
    private static final int GRID_W = LockGrid.COLUMNS * CELL;
    private static final Identifier LOCK = Identifier.fromNamespaceAndPath("lumeninventory", "lock");

    private Button clearButton;
    private int top;

    public StashPanelScreen(Screen parent) {
        super(Component.translatable("lumenstashrange.panel.title"), parent);
    }

    @Override
    protected void init() {
        UiLayout layout = layout();
        top = TITLE_Y + font.lineHeight + 10;
        int left = layout.left();
        int half = layout.halfWidth();
        int actionsY = top;

        this.addRenderableWidget(actionButton("stack", "lumenstashrange.panel.stack", "lumenstashrange.panel.stack_tip",
                left, actionsY, half, StashService.STACK));
        this.addRenderableWidget(actionButton("restock", "lumenstashrange.panel.restock", "lumenstashrange.panel.restock_tip",
                layout.rightX(), actionsY, half, StashService.RESTOCK));

        int below = gridBottom() + 6;
        clearButton = this.addRenderableWidget(Widgets.plain(left, below, half, clearText(),
                Component.translatable("lumenstashrange.panel.clear_tip"), b -> {
                    ClientConfig.get().clearLocks();
                    ClientConfig.save();
                    b.setMessage(clearText());
                    b.active = false;
                }));
        clearButton.active = ClientConfig.get().lockCount() > 0;
        this.addRenderableWidget(Widgets.plain(layout.rightX(), below, half,
                Component.translatable("lumenstashrange.panel.options"), null,
                b -> this.minecraft.setScreenAndShow(OptionsScreen.create(this))));

        addDoneButton();
    }

    private Button actionButton(String sprite, String labelKey, String tipKey, int x, int y, int w, int mode) {
        SpriteIconButton button = SpriteIconButton.builder(Component.translatable(labelKey), b -> {
            StashClient.request(mode);
        }, false).width(w).sprite(Identifier.fromNamespaceAndPath("lumeninventory", sprite), 16, 16).build();
        button.setPosition(x, y);
        button.setTooltip(Tooltip.create(Component.translatable(tipKey)));
        return button;
    }

    private static Component clearText() {
        return Component.translatable("lumenstashrange.panel.clear", ClientConfig.get().lockCount());
    }

    private int gridLeft() {
        return layout().left() + (layout().width() - GRID_W) / 2;
    }

    private int gridTop() {
        return top + theme().buttonHeight() + 22;
    }

    private int gridBottom() {
        return gridTop() + LockGrid.ROWS * CELL + HOTBAR_GAP;
    }

    private int cellY(int row) {
        return gridTop() + row * CELL + (row == LockGrid.ROWS - 1 ? HOTBAR_GAP : 0);
    }

    /** Slot under the cursor, or -1. The offhand cell sits right of the hotbar row. */
    private int slotAt(double mx, double my) {
        int gx = gridLeft();
        for (int row = 0; row < LockGrid.ROWS; row++) {
            int y = cellY(row);
            if (my < y || my >= y + CELL) continue;
            if (mx >= gx && mx < gx + GRID_W) return LockGrid.slotAt((int) ((mx - gx) / CELL), row);
            if (row == LockGrid.ROWS - 1 && mx >= gx + GRID_W + 6 && mx < gx + GRID_W + 6 + CELL) return LockGrid.OFFHAND;
        }
        return -1;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            int slot = slotAt(event.x(), event.y());
            if (slot >= 0 && ClientConfig.get().toggleLock(slot)) {
                ClientConfig.save();
                clearButton.setMessage(clearText());
                clearButton.active = ClientConfig.get().lockCount() > 0;
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        int left = layout().left();
        Palette p = palette();
        g.text(this.font, Component.translatable("lumenstashrange.panel.locks"), left, gridTop() - 12, p.textMuted());
        drawGrid(g, mouseX, mouseY);

        int infoY = gridBottom() + 6 + 24 + 26;
        StashInfo info = ClientState.info();
        Component line = info == null ? Component.translatable("lumenstashrange.panel.no_server")
                : Component.translatable("lumenstashrange.panel.server_info", info.range(), info.maxRange(),
                String.format("%.1f", info.cooldownTicks() / 20.0),
                Component.translatable(info.stackHotbar() ? "lumenstashrange.panel.hotbar_yes" : "lumenstashrange.panel.hotbar_no"));
        g.text(this.font, line, left, infoY, info == null ? p.negative() : p.textMuted());
        Component result = ClientState.lastResult();
        if (!result.getString().isEmpty()) g.text(this.font, result, left, infoY + 12, p.positive());
    }

    private void drawGrid(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Inventory inv = this.minecraft.player == null ? null : this.minecraft.player.getInventory();
        int hovered = slotAt(mouseX, mouseY);
        for (int row = 0; row < LockGrid.ROWS; row++) {
            for (int col = 0; col < LockGrid.COLUMNS; col++) {
                drawCell(g, inv, gridLeft() + col * CELL, cellY(row), LockGrid.slotAt(col, row), hovered);
            }
        }
        drawCell(g, inv, gridLeft() + GRID_W + 6, cellY(LockGrid.ROWS - 1), LockGrid.OFFHAND, hovered);
    }

    private void drawCell(GuiGraphicsExtractor g, Inventory inv, int x, int y, int slot, int hovered) {
        boolean locked = ClientConfig.get().isLocked(slot);
        g.fill(x, y, x + CELL, y + CELL, 0xFF373737);
        g.fill(x + 1, y + 1, x + CELL - 1, y + CELL - 1, slot == hovered ? 0xFFA0A0B0 : 0xFF8B8B8B);
        if (inv != null) {
            ItemStack stack = inv.getItem(slot);
            if (!stack.isEmpty()) g.item(stack, x + 1, y + 1);
        }
        if (locked) {
            g.fill(x + 1, y + 1, x + CELL - 1, y + CELL - 1, 0x88D03030);
            g.blitSprite(RenderPipelines.GUI_TEXTURED, LOCK, x + 4, y + 4, 10, 10);
        }
    }

    @Override
    protected void onLeave() {
        ClientConfig.save();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
