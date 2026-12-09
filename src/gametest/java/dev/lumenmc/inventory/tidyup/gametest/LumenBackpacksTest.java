package dev.lumenmc.inventory.tidyup.gametest;

import dev.lumenmc.backpacks.BackpackData;
import dev.lumenmc.backpacks.BackpackLayout;
import dev.lumenmc.backpacks.BackpackMenu;
import dev.lumenmc.backpacks.BackpackRef;
import dev.lumenmc.backpacks.BackpackSize;
import dev.lumenmc.backpacks.BackpackView;
import dev.lumenmc.backpacks.LumenBackpacks;
import dev.lumenmc.backpacks.ModItems;
import dev.lumenmc.backpacks.OpenData;
import dev.lumenmc.backpacks.StackContainer;
import dev.lumenmc.backpacks.WornBackpack;
import dev.lumenmc.backpacks.api.ItemContainerView;
import dev.lumenmc.backpacks.api.ItemContainers;
import dev.lumenmc.inventory.tidyup.TidyUpModule;
import dev.lumenmc.inventory.tidyup.logic.Op;
import dev.lumenmc.inventory.tidyup.logic.SortOrder;
import dev.lumenmc.inventory.tidyup.net.OpRequest;
import dev.lumenmc.inventory.restock.AutoRestock;
import dev.lumenmc.inventory.tidyup.server.LockMasks;
import dev.lumenmc.inventory.tidyup.server.ServerConfig;
import dev.lumenmc.inventory.tidyup.server.SortService;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BiConsumer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** LumenBackpacks integration, with the real mod loaded next to LumenTidyUp (headless, no window). */
final class LumenBackpacksTest {
    private LumenBackpacksTest() {}

    static void run(ServerPlayer player, BiConsumer<Boolean, String> ck) {
        Inventory inv = player.getInventory();
        inv.clearContent();
        ServerConfig.get().backpackRefill = true;
        ServerConfig.get().backpackRefillShulkers = true;
        ServerConfig.get().backpackRefillOnAction = true;
        LockMasks.remove(player.getUUID());

        ItemStack bag = ModItems.backpack();
        WornBackpack.set(player, bag);
        StackContainer c = new StackContainer(bag, BackpackLayout.TOTAL, BackpackData::read, BackpackData::write, () -> {});
        OpenData data = new OpenData(27, true, true, -1, true, LumenBackpacks.id("forest"), "", false);
        BackpackMenu menu = new BackpackMenu(900, inv, data, c, new BackpackRef.Worn());
        player.containerMenu = menu;
        Item[] types = {Items.STONE, Items.DIRT, Items.SAND, Items.COAL, Items.BREAD, Items.APPLE, Items.GRAVEL, Items.OAK_LOG};
        java.util.Random rnd = new java.util.Random(5);
        for (int i = 0; i < 27; i += 2) c.setItem(i, new ItemStack(types[rnd.nextInt(types.length)], 1 + rnd.nextInt(40)));
        ItemStack core = new ItemStack(Items.NETHER_STAR), pick = new ItemStack(Items.IRON_PICKAXE);
        c.setItem(BackpackLayout.POWER_SLOT, core);
        c.setItem(BackpackLayout.TOOL_SLOT, pick);
        for (int i = 9; i < 20; i++) inv.setItem(i, new ItemStack(types[rnd.nextInt(types.length)], 1 + rnd.nextInt(60)));
        inv.setItem(20, new ItemStack(Items.DIAMOND_PICKAXE));
        inv.setItem(21, new ItemStack(Items.NETHER_STAR));
        Map<String, Long> before = total(inv, c);
        menu.refreshUi();
        int ctl = menu.controlStart();
        ItemStack[] ctlBefore = new ItemStack[BackpackLayout.COLUMNS];
        for (int i = 0; i < ctlBefore.length; i++) ctlBefore[i] = menu.view().getItem(ctl + i).copy();

        // sort the backpack's storage: power and tool slots untouched, storage compacted and ordered
        op(player, menu, Op.SORT, 0, 0L);
        ck.accept(c.getItem(BackpackLayout.POWER_SLOT) == core, "backpack sort left the power slot alone");
        ck.accept(c.getItem(BackpackLayout.TOOL_SLOT) == pick, "backpack sort left the tool slot alone");
        boolean gap = false;
        int lastId = -1;
        for (int i = 0; i < 27; i++) {
            ItemStack s = c.getItem(i);
            if (s.isEmpty()) gap = true;
            else {
                ck.accept(!gap, "backpack storage not compacted at slot " + i);
                int id = BuiltInRegistries.ITEM.getId(s.getItem());
                ck.accept(id >= lastId, "backpack storage not in raw id order at slot " + i);
                lastId = id;
            }
        }
        ck.accept(total(inv, c).equals(before), "backpack sort not conserved");
        ck.accept(controlRowIntact(menu, ctlBefore), "backpack sort changed the control row");

        // inventory -> backpack: the tool and the power core in the inventory go to storage, never into the special slots
        op(player, menu, Op.TRANSFER, 1, 0L);
        ck.accept(c.getItem(BackpackLayout.POWER_SLOT) == core && c.getItem(BackpackLayout.TOOL_SLOT) == pick, "transfer in changed power/tool slots");
        ck.accept(total(inv, c).equals(before), "transfer in not conserved");
        boolean rowsEmpty = true;
        for (int i = 9; i < 36; i++) rowsEmpty &= inv.getItem(i).isEmpty();
        ck.accept(rowsEmpty, "transfer into the backpack left items in the inventory rows (room is 27 slots)");

        // locked inventory slot 12 stays put on the way out
        inv.setItem(12, new ItemStack(Items.EMERALD, 3));
        Map<String, Long> b2 = total(inv, c);
        op(player, menu, Op.TRANSFER, 1, 1L << 12);
        ck.accept(inv.getItem(12).is(Items.EMERALD) && inv.getItem(12).getCount() == 3, "locked slot was moved into the backpack");
        ck.accept(total(inv, c).equals(b2), "locked transfer not conserved");

        // backpack -> inventory
        op(player, menu, Op.TRANSFER, 0, 0L);
        ck.accept(c.getItem(BackpackLayout.POWER_SLOT) == core && c.getItem(BackpackLayout.TOOL_SLOT) == pick, "transfer out changed power/tool slots");
        ck.accept(total(inv, c).equals(b2), "transfer out not conserved");
        ck.accept(inv.getItem(12).getCount() == 3 && inv.getItem(12).is(Items.EMERALD), "locked slot changed by transfer out");
        ck.accept(controlRowIntact(menu, ctlBefore), "transfers changed the control row");

        refill(player, ck);
        scrolled(player, ck);
        sizeCap(player, ck);
        nesting(player, ck);
        player.containerMenu = player.inventoryMenu;
        WornBackpack.set(player, ItemStack.EMPTY);
        inv.clearContent();
        System.out.println("[LumenTidyUp test] lumenbackpacks integration ok");
    }

    /** 108-slot backpack: the window shows 5 rows, but sort / transfer must act on the whole container, whatever the scroll. */
    private static void scrolled(ServerPlayer player, BiConsumer<Boolean, String> ck) {
        Inventory inv = player.getInventory();
        for (int scrollRow : new int[] {7, 3, 0}) {
            inv.clearContent();
            ItemStack bag = ModItems.backpack();
            WornBackpack.set(player, bag);
            StackContainer c = new StackContainer(bag, BackpackLayout.TOTAL, BackpackData::read, BackpackData::write, () -> {});
            OpenData data = new OpenData(108, true, true, -1, true, LumenBackpacks.id("forest"), "", false);
            BackpackMenu menu = new BackpackMenu(901, inv, data, c, new BackpackRef.Worn());
            player.containerMenu = menu;
            String tag = "[108 slots, scroll row " + scrollRow + "] ";
            Item[] types = {Items.STONE, Items.DIRT, Items.SAND, Items.COAL, Items.BREAD, Items.APPLE, Items.GRAVEL, Items.OAK_LOG, Items.GOLD_INGOT, Items.IRON_INGOT};
            java.util.Random rnd = new java.util.Random(11 + scrollRow);
            // scattered over all 108 slots (hidden rows included), with gaps and split stacks of the same item
            for (int i = 0; i < 108; i++) if (rnd.nextInt(10) < 6) c.setItem(i, new ItemStack(types[rnd.nextInt(types.length)], 1 + rnd.nextInt(64)));
            ItemStack core = new ItemStack(Items.NETHER_STAR), pick = new ItemStack(Items.IRON_PICKAXE);
            c.setItem(BackpackLayout.POWER_SLOT, core);
            c.setItem(BackpackLayout.TOOL_SLOT, pick);
            menu.scrollTo(scrollRow);
            menu.refreshUi(); // the power item was set after the menu was built
            ck.accept(menu.scrollRow() == scrollRow, tag + "scrolled to the row, got " + menu.scrollRow());
            int ctl = menu.controlStart();
            ItemStack[] ctlBefore = new ItemStack[BackpackLayout.COLUMNS];
            for (int i = 0; i < ctlBefore.length; i++) ctlBefore[i] = menu.view().getItem(ctl + i).copy();
            Map<String, Long> before = total(inv, c);

            op(player, menu, Op.SORT, 0, 0L);
            boolean gap = false;
            int lastId = -1, filled = 0;
            for (int i = 0; i < 108; i++) {
                ItemStack st = c.getItem(i);
                if (st.isEmpty()) gap = true;
                else {
                    filled++;
                    ck.accept(!gap, tag + "storage not compacted at real slot " + i);
                    int id = BuiltInRegistries.ITEM.getId(st.getItem());
                    ck.accept(id >= lastId, tag + "storage not in id order at real slot " + i);
                    lastId = id;
                }
            }
            ck.accept(filled > 0 && filled < 108 - 10, tag + "sort should have merged the stacks, filled=" + filled);
            ck.accept(total(inv, c).equals(before), tag + "sort changed the per-item totals");
            ck.accept(c.getItem(BackpackLayout.POWER_SLOT) == core && c.getItem(BackpackLayout.TOOL_SLOT) == pick, tag + "sort touched power/tool");
            ck.accept(menu.scrollRow() == scrollRow, tag + "sort moved the scroll to " + menu.scrollRow());
            ck.accept(controlRowIntact(menu, ctlBefore), tag + "sort changed the control row");

            // inventory -> backpack reaches the hidden rows too (first free storage slot, whatever is shown)
            for (int i = 9; i < 36; i++) inv.setItem(i, new ItemStack(types[rnd.nextInt(types.length)], 1 + rnd.nextInt(64)));
            Map<String, Long> b2 = total(inv, c);
            op(player, menu, Op.TRANSFER, 1, 0L);
            ck.accept(total(inv, c).equals(b2), tag + "transfer in not conserved");
            boolean rowsEmpty = true;
            for (int i = 9; i < 36; i++) rowsEmpty &= inv.getItem(i).isEmpty();
            ck.accept(rowsEmpty, tag + "transfer in left items although the backpack has room in hidden rows");
            ck.accept(c.getItem(BackpackLayout.POWER_SLOT) == core && c.getItem(BackpackLayout.TOOL_SLOT) == pick, tag + "transfer touched power/tool");
            ck.accept(controlRowIntact(menu, ctlBefore), tag + "transfer in changed the control row");

            // backpack -> inventory takes from hidden rows too: everything that fits leaves
            op(player, menu, Op.TRANSFER, 0, 0L);
            ck.accept(total(inv, c).equals(b2), tag + "transfer out not conserved");
            int left = 0;
            for (int i = 0; i < 108; i++) if (!c.getItem(i).isEmpty()) left++;
            boolean invFull = true;
            for (int i = 9; i < 36; i++) invFull &= !inv.getItem(i).isEmpty();
            ck.accept(left == 0 || invFull, tag + "transfer out left " + left + " backpack stacks although the inventory has room");
            ck.accept(controlRowIntact(menu, ctlBefore), tag + "transfer out changed the control row");
        }
        inv.clearContent();
        player.containerMenu = player.inventoryMenu;
        WornBackpack.set(player, ItemStack.EMPTY);
    }

    private static void refill(ServerPlayer player, BiConsumer<Boolean, String> ck) {
        Inventory inv = player.getInventory();
        inv.clearContent();
        player.containerMenu = player.inventoryMenu;
        ItemStack bag = ModItems.backpack();
        WornBackpack.set(player, bag);
        ItemContainerView view = ItemContainers.viewOf(bag).orElseThrow();
        view.set(0, new ItemStack(Items.STONE, 40));
        ItemStack box = new ItemStack(Items.SHULKER_BOX);
        ItemContainers.viewOf(box).orElseThrow().insert(new ItemStack(Items.DIRT, 20));
        ItemContainers.viewOf(box).orElseThrow().insert(new ItemStack(Items.STONE, 30));
        view.set(1, box);

        // Restock / Fill stacks in the plain inventory pull from the backpack, then from its shulker
        inv.setItem(10, new ItemStack(Items.STONE, 10));
        inv.setItem(11, new ItemStack(Items.DIRT, 60));
        Map<String, Long> before = total(inv, ItemContainers.backpacksOf(player));
        var res = TidyUpModule.handle(player, new OpRequest(player.inventoryMenu.containerId, Op.STACK_FILL.id, 1, SortOrder.RAW_ID.id, 0L, List.of(), List.of(), List.of(), List.of()));
        ck.accept(res.status() == 0, "fill from backpack status " + res.status());
        ck.accept(inv.getItem(10).getCount() == 64 && inv.getItem(11).getCount() == 64, "fill topped up from the backpack: " + inv.getItem(10).getCount() + "/" + inv.getItem(11).getCount());
        ck.accept(total(inv, ItemContainers.backpacksOf(player)).equals(before), "refill action not conserved");
        // the loose stone (40) went first, then the shulker: 54 needed -> 40 loose + 14 from the box
        ItemContainerView fresh = ItemContainers.viewOf(bag).orElseThrow(); // views cache their slots: reopen
        ck.accept(fresh.get(0).isEmpty(), "loose backpack stone used first");
        ck.accept(ItemContainers.viewOf(fresh.get(1)).orElseThrow().count(s -> s.is(Items.STONE)) == 16, "shulker stone left 16");

        // shulkers off: only loose items
        ServerConfig.get().backpackRefillShulkers = false;
        inv.setItem(10, new ItemStack(Items.STONE, 1));
        TidyUpModule.handle(player, new OpRequest(player.inventoryMenu.containerId, Op.STACK_FILL.id, 1, SortOrder.RAW_ID.id, 0L, List.of(), List.of(), List.of(), List.of()));
        ck.accept(inv.getItem(10).getCount() == 1, "shulkers off: nothing taken from the shulker");
        ServerConfig.get().backpackRefillShulkers = true;

        // automatic hotbar refill when the last item is used up
        ItemContainers.viewOf(bag).orElseThrow().set(2, new ItemStack(Items.COBBLESTONE, 30));
        inv.setItem(3, new ItemStack(Items.COBBLESTONE, 1));
        inv.setItem(4, new ItemStack(Items.COBBLESTONE, 1));
        inv.setItem(5, new ItemStack(Items.COBBLESTONE, 5));
        AutoRestock.forget(player.getUUID());
        AutoRestock.tickPlayer(player);
        inv.setItem(3, ItemStack.EMPTY);
        inv.setItem(4, ItemStack.EMPTY);
        inv.setItem(5, ItemStack.EMPTY);
        LockMasks.set(player.getUUID(), 1L << 4);
        AutoRestock.tickPlayer(player);
        ck.accept(inv.getItem(3).is(Items.COBBLESTONE) && inv.getItem(3).getCount() == 30, "hotbar slot refilled when its last item was used: " + inv.getItem(3));
        ck.accept(inv.getItem(4).isEmpty(), "locked hotbar slot was refilled");
        ck.accept(inv.getItem(5).isEmpty(), "a stack that vanished at once (not used up one by one) was refilled");
        LockMasks.remove(player.getUUID());
    }

    /** LumenBackpacks 0.4.2 caps a backpack's contents at 1,000,000 bytes: nothing LumenTidyUp does may grow it past that. */
    private static void sizeCap(ServerPlayer player, BiConsumer<Boolean, String> ck) {
        Inventory inv = player.getInventory();

        // transfer into the window: only what fits under the cap goes in, the rest stays in the inventory
        inv.clearContent();
        BackpackMenu menu = open(player, 902);
        StackContainer c = menu.serverContainer();
        for (int i = 0; i < 3; i++) c.setItem(i, heavy(300, i));
        for (int i = 0; i < 3; i++) inv.setItem(9 + i, heavy(300, 10 + i));
        inv.setItem(12, new ItemStack(Items.COBBLESTONE, 64));
        Map<String, Long> before = deep(inv, c);
        op(player, menu, Op.TRANSFER, 1, 0L);
        ck.accept(bytes(c) <= BackpackSize.MAX_BYTES, "cap: transfer grew the backpack to " + bytes(c));
        ck.accept(deep(inv, c).equals(before), "cap: transfer not conserved");
        ck.accept(count(inv, Items.PAPER) == 3 && count(inv, Items.COBBLESTONE) == 0, "cap: heavy items stay, light ones go in: paper=" + count(inv, Items.PAPER) + " cobble=" + count(inv, Items.COBBLESTONE));

        // shulkers inside the backpack count against the same cap (to-shulkers, empty box)
        inv.clearContent();
        menu = open(player, 903);
        c = menu.serverContainer();
        for (int i = 0; i < 3; i++) c.setItem(i, heavy(300, i));
        c.setItem(3, new ItemStack(Items.SHULKER_BOX));
        for (int i = 0; i < 3; i++) inv.setItem(9 + i, heavy(300, 20 + i));
        inv.setItem(12, new ItemStack(Items.COBBLESTONE, 64));
        before = deep(inv, c);
        shulkerOp(player, menu, Op.TO_SHULKERS, 1);
        ck.accept(bytes(c) <= BackpackSize.MAX_BYTES, "cap: to-shulkers grew the backpack to " + bytes(c));
        ck.accept(deep(inv, c).equals(before), "cap: to-shulkers not conserved");
        ck.accept(count(inv, Items.PAPER) == 3 && count(inv, Items.COBBLESTONE) == 0, "cap: to-shulkers keeps heavy items out only: paper=" + count(inv, Items.PAPER) + " cobble=" + count(inv, Items.COBBLESTONE));

        // a backpack already over the cap can still be sorted, and merged stacks / moves inside it still happen
        inv.clearContent();
        menu = open(player, 904);
        c = menu.serverContainer();
        for (int i = 0; i < 5; i++) c.setItem(26 - i, heavy(300, 30 + i));
        c.setItem(1, new ItemStack(Items.STONE, 10));
        c.setItem(3, new ItemStack(Items.STONE, 10));
        ItemStack box = new ItemStack(Items.SHULKER_BOX);
        ItemContainers.viewOf(box).orElseThrow().insert(new ItemStack(Items.DIRT, 5));
        c.setItem(5, box);
        c.setItem(7, new ItemStack(Items.DIRT, 30));
        before = deep(inv, c);
        var res = shulkerOp(player, menu, Op.SORT, 0);
        ck.accept(res.status() == 0, "cap: sorting an over-cap backpack, status " + res.status());
        ck.accept(deep(inv, c).equals(before), "cap: over-cap sort not conserved");
        ck.accept(c.getItem(0).getCount() > 0 && count(c, Items.STONE) == 1 && count(c, Items.DIRT) == 0, "cap: over-cap sort compacts, merges and fills the shulker inside");

        // over the cap: merging into existing stacks still works, new heavy data does not go in
        inv.setItem(9, new ItemStack(Items.STONE, 7));
        inv.setItem(10, heavy(300, 40));
        before = deep(inv, c);
        long size = bytes(c);
        op(player, menu, Op.TRANSFER, 1, 0L);
        ck.accept(deep(inv, c).equals(before), "cap: over-cap transfer not conserved");
        ck.accept(inv.getItem(9).isEmpty() && inv.getItem(10).is(Items.PAPER) && bytes(c) <= size + 8, "cap: over-cap transfer merges only: " + inv.getItem(10) + " " + (bytes(c) - size));
    }

    /** A backpack (or something carrying one) never goes into a shulker or a backpack. */
    private static void nesting(ServerPlayer player, BiConsumer<Boolean, String> ck) {
        Inventory inv = player.getInventory();
        ItemStack bundle = new ItemStack(Items.BUNDLE);
        bundle.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(List.of(ItemStackTemplate.fromNonEmptyStack(ModItems.backpack()))));
        for (ItemStack carrier : new ItemStack[] {ModItems.backpack(), bundle}) {
            String what = "nesting " + carrier.getItem() + ": ";
            // sort / to-shulkers in a chest, with an empty shulker in it
            inv.clearContent();
            SimpleContainer chest = new SimpleContainer(27);
            ChestMenu cm = ChestMenu.threeRows(905, inv, chest);
            player.containerMenu = cm;
            chest.setItem(0, new ItemStack(Items.SHULKER_BOX));
            inv.setItem(9, carrier.copy());
            TidyUpModule.handle(player, shulkerReq(cm.containerId, Op.TO_SHULKERS, 1));
            ck.accept(inner(chest.getItem(0)) == 0 && inv.getItem(9).is(carrier.getItem()), what + "to-shulkers put it into a shulker");
            // same through the backpack window
            inv.clearContent();
            BackpackMenu menu = open(player, 906);
            StackContainer c = menu.serverContainer();
            c.setItem(0, new ItemStack(Items.SHULKER_BOX));
            inv.setItem(9, carrier.copy());
            for (Op o : new Op[] {Op.TO_SHULKERS, Op.TRANSFER, Op.STACK_FILL, Op.RESTOCK}) shulkerOp(player, menu, o, 1);
            ck.accept(inner(c.getItem(0)) == 0 && count(c, carrier.getItem()) == 0 && inv.getItem(9).is(carrier.getItem()), what + "went into the backpack");
            // an open shulker box
            inv.clearContent();
            SimpleContainer boxInv = new SimpleContainer(27);
            ShulkerBoxMenu sm = new ShulkerBoxMenu(907, inv, boxInv);
            player.containerMenu = sm;
            inv.setItem(9, carrier.copy());
            TidyUpModule.handle(player, shulkerReq(sm.containerId, Op.TRANSFER, 1));
            ck.accept(boxInv.isEmpty() && inv.getItem(9).is(carrier.getItem()), what + "transfer into an open shulker");
        }
    }

    private static BackpackMenu open(ServerPlayer player, int id) {
        ItemStack bag = ModItems.backpack();
        WornBackpack.set(player, bag);
        StackContainer c = new StackContainer(bag, BackpackLayout.TOTAL, BackpackData::read, BackpackData::write, () -> {});
        OpenData data = new OpenData(27, true, true, -1, true, LumenBackpacks.id("forest"), "", false);
        BackpackMenu menu = new BackpackMenu(id, player.getInventory(), data, c, new BackpackRef.Worn());
        player.containerMenu = menu;
        return menu;
    }

    private static OpRequest shulkerReq(int id, Op op, int scope) {
        return new OpRequest(id, op.id, scope, SortOrder.RAW_ID.id, 0L, List.of(), List.of(), List.of(), List.of(), true, false, false, false);
    }

    private static SortService.Result shulkerOp(ServerPlayer player, BackpackMenu menu, Op op, int scope) {
        return TidyUpModule.handle(player, shulkerReq(menu.containerId, op, scope));
    }

    private static ItemStack heavy(int kb, int seed) {
        byte[] noise = new byte[kb * 1000];
        new java.util.Random(seed).nextBytes(noise);
        CompoundTag t = new CompoundTag();
        t.putByteArray("noise", noise);
        ItemStack s = new ItemStack(Items.PAPER);
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
        return s;
    }

    private static long bytes(StackContainer c) {
        return BackpackSize.total(c.getItems());
    }

    private static long inner(ItemStack box) {
        return box.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItemCopyStream().count();
    }

    /** Per-item totals, shulker contents included. */
    private static Map<String, Long> deep(Inventory inv, StackContainer c) {
        Map<String, Long> m = total(inv, c);
        for (net.minecraft.world.Container side : new net.minecraft.world.Container[] {inv, c}) {
            for (int i = 0; i < side.getContainerSize(); i++) {
                side.getItem(i).getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItemCopyStream().forEach(x -> add(m, x));
            }
        }
        return m;
    }

    /** Stacks of an item loose in a container (not inside shulkers). */
    private static int count(net.minecraft.world.Container c, Item item) {
        int n = 0;
        for (int i = 0; i < c.getContainerSize(); i++) if (c.getItem(i).is(item)) n++;
        return n;
    }

    private static boolean controlRowIntact(BackpackMenu menu, ItemStack[] before) {
        menu.refreshUi();
        for (int i = 0; i < before.length; i++) {
            if (!ItemStack.matches(menu.view().getItem(menu.controlStart() + i), before[i])) return false;
        }
        return true;
    }

    private static void op(ServerPlayer player, BackpackMenu menu, Op op, int scope, long locked) {
        TidyUpModule.handle(player, new OpRequest(menu.containerId, op.id, scope, SortOrder.RAW_ID.id, locked, List.of(), List.of(), List.of(), List.of()));
    }

    private static Map<String, Long> total(Inventory inv, StackContainer c) {
        Map<String, Long> m = new TreeMap<>();
        for (int i = 0; i < inv.getContainerSize(); i++) add(m, inv.getItem(i));
        for (int i = 0; i < c.getContainerSize(); i++) add(m, c.getItem(i));
        return m;
    }

    private static Map<String, Long> total(Inventory inv, List<ItemContainerView> views) {
        Map<String, Long> m = new TreeMap<>();
        for (int i = 0; i < inv.getContainerSize(); i++) add(m, inv.getItem(i));
        for (ItemContainerView v : views) {
            for (ItemStack s : v.stacks()) {
                add(m, s);
                ItemContainers.viewOf(s).ifPresent(inner -> { if (!inner.kind().equals(v.kind())) for (ItemStack x : inner.stacks()) add(m, x); });
            }
        }
        return m;
    }

    private static void add(Map<String, Long> m, ItemStack s) {
        if (s.isEmpty()) return;
        m.merge(BuiltInRegistries.ITEM.getKey(s.getItem()).toString(), (long) s.getCount(), Long::sum);
    }
}
