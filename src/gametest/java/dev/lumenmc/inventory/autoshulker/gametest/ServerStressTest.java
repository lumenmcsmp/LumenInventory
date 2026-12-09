package dev.lumenmc.inventory.autoshulker.gametest;

import dev.lumenmc.inventory.autoshulker.logic.ShulkerStore;
import dev.lumenmc.inventory.autoshulker.server.ServerConfig;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Headless dedicated-server test (./gradlew runServerTest): real Inventory.add and real shift-clicks through the
 * mixins, with item conservation counted inside shulkers too. Exits 0 on success, 1 on failure.
 */
public class ServerStressTest implements ModInitializer {
    private static final Item[] FILL = {Items.COBBLESTONE, Items.STONE, Items.OAK_LOG, Items.SAND, Items.GRAVEL,
            Items.COAL, Items.IRON_INGOT, Items.BREAD, Items.OAK_PLANKS, Items.TORCH};
    private static final Item[] LOOT = {Items.DIRT, Items.DIAMOND, Items.APPLE, Items.COBBLESTONE, Items.SAND, Items.IRON_SWORD};

    private int ticks;
    private boolean failed;
    private ServerPlayer player;

    @Override
    public void onInitialize() {
        if (!"autoshulker".equals(System.getProperty("lumeninventory.servertest"))) return;
        ServerTickEvents.END_SERVER_TICK.register(this::tick);
    }

    private void tick(MinecraftServer server) {
        if (++ticks != 40) return;
        try {
            player = FakePlayer.get(server.overworld());
            pickupGoesToShulker();
            noShulkerNoChange();
            holdingBoxPreferred();
            fullShulkerLeavesRemainder();
            shiftClickOverflow();
            shiftClickNotFull();
            disabledAndDimension();
            playerPrefs();
            alwaysMode();
            partialAddReturnsFalse();
            lootShulkerSkipped();
            brokenServerConfig();
            filterRules();
            filterLimit();
            backpackNeverBoxed();
            specialItemsOwnType();
            fuzz();
            stackedShulkers();
            if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("lumenbackpacks")) new BackpackTests(player, this::check).run();
            else log("lumenbackpacks not loaded: backpack tests skipped");
        } catch (Throwable t) {
            t.printStackTrace();
            fail("exception " + t);
        }
        ServerConfig.get().enabled = true;
        dev.lumenmc.inventory.autoshulker.server.PlayerPrefs.forget(player);
        log(failed ? "FAILED" : "ALL OK");
        server.halt(false);
        Runtime.getRuntime().halt(failed ? 1 : 0);
    }

    /** Full inventory except {@code empty} slots, with a stack of {@code boxes} empty shulkers in slot 20. */
    private Inventory withStack(int boxes, int... empty) {
        Inventory inv = fullInventory();
        inv.setItem(20, new ItemStack(Items.SHULKER_BOX, boxes));
        for (int s : empty) inv.setItem(s, ItemStack.EMPTY);
        ServerConfig.get().peelStacks = true;
        dev.lumenmc.inventory.autoshulker.server.PlayerPrefs.forget(player);
        return inv;
    }

    private static int shulkerCount(Inventory inv) {
        int n = 0;
        for (int i = 0; i < 36; i++) if (inv.getItem(i).is(Items.SHULKER_BOX)) n += inv.getItem(i).getCount();
        return n;
    }

    /** A stack of empty shulkers (LumenStackableShulkers): one box is taken off when a slot is free to use it. */
    private void stackedShulkers() {
        Inventory inv = withStack(5, 25);
        check(inv.getItem(20).getMaxStackSize() >= 5, "this check needs LumenStackableShulkers loaded");
        ItemStack in = new ItemStack(Items.DIRT, 40);
        check(inv.add(in) && in.isEmpty(), "peel: pickup for the last slot not absorbed");
        check(inv.getItem(20).getCount() == 4 && shulkerCount(inv) == 5, "peel: box count " + inv.getItem(20).getCount() + "/" + shulkerCount(inv));
        check(inv.getItem(25).is(Items.SHULKER_BOX) && inBoxes(inv, Items.DIRT) == 40, "peel: dirt not in the new box");
        // the new box is used from now on, no second one is taken
        ItemStack more = new ItemStack(Items.APPLE, 10);
        check(inv.add(more) && inv.getItem(20).getCount() == 4 && inBoxes(inv, Items.APPLE) == 10, "peel: took a second box");

        // no free slot: nothing to put a box in
        inv = withStack(5);
        ItemStack full = new ItemStack(Items.DIRT, 5);
        check(!inv.add(full) && full.getCount() == 5 && inv.getItem(20).getCount() == 5, "peel without a free slot");

        // two free slots: vanilla takes one, no box is taken yet
        inv = withStack(5, 25, 26);
        check(inv.add(new ItemStack(Items.DIRT, 5)) && inv.getItem(20).getCount() == 5 && inv.getItem(25).is(Items.DIRT), "peeled too early");

        // the last slot is a locked (reserved) one, or the switch is off
        inv = withStack(5, 25);
        dev.lumenmc.inventory.autoshulker.server.PlayerPrefs.set(player,
                new dev.lumenmc.inventory.autoshulker.net.PrefsPayload(true, true, true, 1L << 25));
        inv.add(new ItemStack(Items.DIRT, 5));
        check(inv.getItem(20).getCount() == 5 && inv.getItem(25).is(Items.DIRT), "a box was put in a locked slot");
        inv = withStack(5, 25);
        ServerConfig.get().peelStacks = false;
        inv.add(new ItemStack(Items.DIRT, 5));
        check(inv.getItem(20).getCount() == 5 && inv.getItem(25).is(Items.DIRT), "peelStacks=false still peeled");

        // "always" mode: any free slot will do
        inv = withStack(2, 25, 26);
        dev.lumenmc.inventory.autoshulker.server.PlayerPrefs.set(player, new dev.lumenmc.inventory.autoshulker.net.PrefsPayload(
                true, true, false, 0L, true, dev.lumenmc.inventory.autoshulker.logic.ItemFilter.NONE));
        ItemStack always = new ItemStack(Items.DIRT, 30);
        check(inv.add(always) && always.isEmpty() && inBoxes(inv, Items.DIRT) == 30 && shulkerCount(inv) == 2, "always mode did not use the stack");
        check(inv.getItem(26).isEmpty(), "always mode used a second slot");

        // shift-click out of a chest with one free slot
        inv = withStack(3, 25);
        SimpleContainer chest = new SimpleContainer(27);
        chest.setItem(0, new ItemStack(Items.DIAMOND, 12));
        chest.setItem(1, new ItemStack(Items.EMERALD, 7));
        ChestMenu menu = ChestMenu.threeRows(55, inv, chest);
        player.containerMenu = menu;
        menu.clicked(0, 0, ContainerInput.QUICK_MOVE, player);
        menu.clicked(1, 0, ContainerInput.QUICK_MOVE, player);
        player.containerMenu = player.inventoryMenu;
        check(chest.isEmpty() && inBoxes(inv, Items.DIAMOND) == 12 && inBoxes(inv, Items.EMERALD) == 7, "shift-click did not use the stack");
        check(shulkerCount(inv) == 3, "shift-click: box count " + shulkerCount(inv));
        ServerConfig.get().peelStacks = true;
        dev.lumenmc.inventory.autoshulker.server.PlayerPrefs.forget(player);
        log("stacked shulkers ok");
    }

    /** 36 slots full of full stacks; boxes at the given slots (the rest is filler). */
    private Inventory fullInventory(int... boxSlots) {
        Inventory inv = player.getInventory();
        inv.clearContent();
        for (int i = 0; i < 36; i++) inv.setItem(i, new ItemStack(FILL[i % FILL.length], 64));
        for (int s : boxSlots) inv.setItem(s, new ItemStack(Items.SHULKER_BOX));
        ServerConfig.get().enabled = true;
        ServerConfig.get().autoPickup = true;
        ServerConfig.get().shiftClick = true;
        ServerConfig.get().disabledDimensions.clear();
        return inv;
    }

    private static int inBoxes(Inventory inv, Item item) {
        int n = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack b = inv.getItem(i);
            if (!ShulkerStore.isShulker(b)) continue;
            for (ItemStack s : ShulkerStore.read(b)) if (s.is(item)) n += s.getCount();
        }
        return n;
    }

    private void pickupGoesToShulker() {
        Inventory inv = fullInventory(5);
        Map<String, Long> before = count(inv, null);
        ItemStack in = new ItemStack(Items.DIRT, 40);
        boolean ok = inv.add(in);
        check(ok && in.isEmpty(), "pickup: add=" + ok + " left=" + in.getCount());
        check(inBoxes(inv, Items.DIRT) == 40, "pickup: shulker holds " + inBoxes(inv, Items.DIRT));
        Map<String, Long> after = count(inv, null);
        before.merge("minecraft:dirt", 40L, Long::sum);
        check(before.equals(after), "pickup not conserved " + before + " vs " + after);
        log("pickup into shulker OK");
    }

    private void noShulkerNoChange() {
        Inventory inv = fullInventory();
        ItemStack in = new ItemStack(Items.DIRT, 40);
        boolean ok = inv.add(in);
        check(!ok && in.getCount() == 40, "no shulker: add=" + ok + " left=" + in.getCount());
        log("no shulker leaves item alone OK");
    }

    private void holdingBoxPreferred() {
        Inventory inv = fullInventory(2, 7);
        ShulkerStore.insert(inv.getItem(7), new ItemStack(Items.DIAMOND, 3));
        inv.add(new ItemStack(Items.DIAMOND, 5));
        int a = 0, b = 0;
        for (ItemStack s : ShulkerStore.read(inv.getItem(2))) if (s.is(Items.DIAMOND)) a += s.getCount();
        for (ItemStack s : ShulkerStore.read(inv.getItem(7))) if (s.is(Items.DIAMOND)) b += s.getCount();
        check(a == 0 && b == 8, "holding box preferred: empty=" + a + " holder=" + b);
        log("matching shulker preferred OK");
    }

    private void fullShulkerLeavesRemainder() {
        Inventory inv = fullInventory(0);
        for (int i = 0; i < 27; i++) ShulkerStore.insert(inv.getItem(0), new ItemStack(Items.STONE, 64));
        ItemStack in = new ItemStack(Items.DIRT, 9);
        boolean ok = inv.add(in);
        check(!ok && in.getCount() == 9, "full shulker: add=" + ok + " left=" + in.getCount());
        check(inBoxes(inv, Items.STONE) == 27 * 64, "full shulker lost content");
        log("full shulker leaves remainder OK");
    }

    private ChestMenu openChest(SimpleContainer chest) {
        ChestMenu menu = ChestMenu.sixRows(91, player.getInventory(), chest);
        player.containerMenu = menu;
        return menu;
    }

    private void shiftClickOverflow() {
        Inventory inv = fullInventory(3);
        SimpleContainer chest = new SimpleContainer(54);
        chest.setItem(4, new ItemStack(Items.DIAMOND, 12));
        ChestMenu menu = openChest(chest);
        Map<String, Long> before = count(inv, chest);
        menu.clicked(4, 0, ContainerInput.QUICK_MOVE, player);
        check(chest.getItem(4).isEmpty(), "shift-click: chest still has " + chest.getItem(4).getCount());
        check(inBoxes(inv, Items.DIAMOND) == 12, "shift-click: shulker holds " + inBoxes(inv, Items.DIAMOND));
        check(before.equals(count(inv, chest)), "shift-click not conserved");
        log("shift-click overflow OK");
    }

    private void shiftClickNotFull() {
        Inventory inv = fullInventory(3);
        inv.setItem(20, ItemStack.EMPTY);
        SimpleContainer chest = new SimpleContainer(54);
        chest.setItem(4, new ItemStack(Items.DIAMOND, 12));
        ChestMenu menu = openChest(chest);
        menu.clicked(4, 0, ContainerInput.QUICK_MOVE, player);
        check(inBoxes(inv, Items.DIAMOND) == 0, "shift-click with room still used a shulker");
        check(inv.getItem(20).is(Items.DIAMOND), "vanilla shift-click did not place the item");
        log("shift-click with free slot stays vanilla OK");
    }

    private void disabledAndDimension() {
        Inventory inv = fullInventory(1);
        ServerConfig.get().enabled = false;
        ItemStack in = new ItemStack(Items.DIRT, 4);
        check(!inv.add(in) && in.getCount() == 4, "disabled still stored");
        ServerConfig.get().enabled = true;
        ServerConfig.get().disabledDimensions.add("minecraft:overworld");
        check(!inv.add(in) && in.getCount() == 4, "disabled dimension still stored");
        ServerConfig.get().disabledDimensions.clear();
        ServerConfig.get().autoPickup = false;
        check(!inv.add(in) && in.getCount() == 4, "autoPickup=false still stored");
        log("config switches OK");
    }

    private void playerPrefs() {
        Inventory inv = fullInventory(2, 6);
        // slot 2 locked + skipLockedBoxes: everything goes to slot 6
        dev.lumenmc.inventory.autoshulker.server.PlayerPrefs.set(player, new dev.lumenmc.inventory.autoshulker.net.PrefsPayload(true, true, true, 1L << 2));
        inv.add(new ItemStack(Items.DIRT, 10));
        int a = 0;
        for (ItemStack s : ShulkerStore.read(inv.getItem(2))) if (s.is(Items.DIRT)) a += s.getCount();
        check(a == 0 && inBoxes(inv, Items.DIRT) == 10, "locked shulker was filled (locked=" + a + ")");
        // lock without the switch: slot 2 is a valid target again (first box in order)
        dev.lumenmc.inventory.autoshulker.server.PlayerPrefs.set(player, new dev.lumenmc.inventory.autoshulker.net.PrefsPayload(true, true, false, 1L << 2));
        inv.add(new ItemStack(Items.APPLE, 10));
        int b = 0;
        for (ItemStack s : ShulkerStore.read(inv.getItem(2))) if (s.is(Items.APPLE)) b += s.getCount();
        check(b == 10, "lock without switch should not matter (got " + b + ")");
        // player turned pickup off
        dev.lumenmc.inventory.autoshulker.server.PlayerPrefs.set(player, new dev.lumenmc.inventory.autoshulker.net.PrefsPayload(false, true, false, 0L));
        ItemStack in = new ItemStack(Items.DIAMOND, 4);
        check(!inv.add(in) && in.getCount() == 4, "pickup pref off still stored");
        // player turned shift-click off
        dev.lumenmc.inventory.autoshulker.server.PlayerPrefs.set(player, new dev.lumenmc.inventory.autoshulker.net.PrefsPayload(true, false, false, 0L));
        SimpleContainer chest = new SimpleContainer(54);
        chest.setItem(0, new ItemStack(Items.DIAMOND, 5));
        openChest(chest).clicked(0, 0, ContainerInput.QUICK_MOVE, player);
        check(chest.getItem(0).getCount() == 5, "shift-click pref off still stored");
        dev.lumenmc.inventory.autoshulker.server.PlayerPrefs.forget(player);
        log("player prefs and locks OK");
    }

    private static void prefs(ServerPlayer p, boolean always, int mode, java.util.List<String> entries) {
        dev.lumenmc.inventory.autoshulker.server.PlayerPrefs.set(p, new dev.lumenmc.inventory.autoshulker.net.PrefsPayload(true, true, false, 0L, always,
                new dev.lumenmc.inventory.autoshulker.logic.ItemFilter(mode, entries)));
    }

    private void alwaysMode() {
        Inventory inv = fullInventory(5);
        inv.setItem(20, ItemStack.EMPTY); // free slot: default mode must leave it vanilla
        dev.lumenmc.inventory.autoshulker.server.PlayerPrefs.forget(player);
        inv.add(new ItemStack(Items.DIRT, 10));
        check(inBoxes(inv, Items.DIRT) == 0 && inv.getItem(20).is(Items.DIRT), "default mode used a shulker with room");
        inv.setItem(20, ItemStack.EMPTY);
        Map<String, Long> before = count(inv, null);
        prefs(player, true, 0, java.util.List.of());
        ItemStack in = new ItemStack(Items.DIRT, 70);
        check(inv.add(in) && in.isEmpty(), "always: add failed");
        check(inBoxes(inv, Items.DIRT) == 70 && inv.getItem(20).isEmpty(), "always: shulker holds " + inBoxes(inv, Items.DIRT));
        before.merge("minecraft:dirt", 70L, Long::sum);
        check(before.equals(count(inv, null)), "always: not conserved");
        // no shulker at all: falls back to vanilla
        Inventory inv2 = fullInventory();
        inv2.setItem(20, ItemStack.EMPTY);
        prefs(player, true, 0, java.util.List.of());
        inv2.add(new ItemStack(Items.DIRT, 5));
        check(inv2.getItem(20).is(Items.DIRT) && inv2.getItem(20).getCount() == 5, "always without shulker did not fall back");
        // full shulker: remainder goes to vanilla slot
        Inventory inv3 = fullInventory(0);
        for (int i = 0; i < 27; i++) ShulkerStore.insert(inv3.getItem(0), new ItemStack(Items.STONE, 64));
        inv3.setItem(20, ItemStack.EMPTY);
        prefs(player, true, 0, java.util.List.of());
        inv3.add(new ItemStack(Items.DIRT, 9));
        check(inv3.getItem(20).is(Items.DIRT) && inBoxes(inv3, Items.STONE) == 27 * 64, "always with full shulker lost items");
        dev.lumenmc.inventory.autoshulker.server.PlayerPrefs.forget(player);
        log("always mode OK");
    }

    /** Inventory.add must say false while items are left over (callers drop the rest on false), even after a partial store. */
    private void partialAddReturnsFalse() {
        Inventory inv = fullInventory(0);
        for (int i = 0; i < 26; i++) ShulkerStore.insert(inv.getItem(0), new ItemStack(Items.STONE, 64));
        // exactly one empty slot left: room for 64 dirt
        Map<String, Long> before = count(inv, null);
        ItemStack in = new ItemStack(Items.DIRT, 100);
        boolean ok = inv.add(in);
        check(!ok && in.getCount() == 36, "partial: add=" + ok + " left=" + in.getCount());
        check(inBoxes(inv, Items.DIRT) == 64, "partial: shulker holds " + inBoxes(inv, Items.DIRT));
        before.merge("minecraft:dirt", 64L, Long::sum);
        check(before.equals(count(inv, null)), "partial: not conserved");
        log("partial store returns false OK");
    }

    private void lootShulkerSkipped() {
        Inventory inv = fullInventory(0, 1);
        inv.getItem(0).set(net.minecraft.core.component.DataComponents.CONTAINER_LOOT, new net.minecraft.world.item.component.SeededContainerLoot(
                net.minecraft.world.level.storage.loot.BuiltInLootTables.SPAWN_BONUS_CHEST, 0L));
        inv.add(new ItemStack(Items.DIRT, 10));
        int loot = 0;
        for (ItemStack s : ShulkerStore.read(inv.getItem(0))) loot += s.getCount();
        check(loot == 0 && inBoxes(inv, Items.DIRT) == 10, "loot shulker was filled (" + loot + ")");
        log("loot-table shulker skipped OK");
    }

    /** A broken config is never overwritten, and a failed reload keeps the running settings. */
    private void brokenServerConfig() throws java.io.IOException {
        java.nio.file.Path f = dev.lumenmc.inventory.core.ConfigFiles.file("autoshulker-server.json");
        String good = java.nio.file.Files.readString(f);
        ServerConfig.get().autoPickup = false;
        try {
            java.nio.file.Files.writeString(f, "{ not json");
            check(!ServerConfig.load(), "broken config reported as loaded");
            check(!ServerConfig.get().autoPickup, "reload of a broken file replaced the running settings");
            check(!ServerConfig.save(), "save went through on a broken file");
            check(java.nio.file.Files.readString(f).equals("{ not json"), "broken config was overwritten");
        } finally {
            java.nio.file.Files.writeString(f, good);
            check(ServerConfig.load(), "good config did not load again");
            ServerConfig.get().autoPickup = true;
        }
        log("broken server config untouched OK");
    }

    private void filterRules() {
        Inventory inv = fullInventory(5);
        // allow list, full-inventory mode
        prefs(player, false, 1, java.util.List.of("minecraft:diamond"));
        ItemStack dirt = new ItemStack(Items.DIRT, 8);
        check(!inv.add(dirt) && dirt.getCount() == 8, "allow list stored an unlisted item");
        check(inv.add(new ItemStack(Items.DIAMOND, 8)) && inBoxes(inv, Items.DIAMOND) == 8, "allow list did not store the listed item");
        // deny list
        prefs(player, false, 2, java.util.List.of("minecraft:diamond"));
        ItemStack d2 = new ItemStack(Items.DIAMOND, 4);
        check(!inv.add(d2) && d2.getCount() == 4, "deny list stored a denied item");
        check(inv.add(new ItemStack(Items.DIRT, 4)) && inBoxes(inv, Items.DIRT) == 4, "deny list blocked an allowed item");
        // always + allow list: unlisted stays vanilla (free slot)
        inv.setItem(20, ItemStack.EMPTY);
        prefs(player, true, 1, java.util.List.of("minecraft:diamond"));
        inv.add(new ItemStack(Items.SAND, 3));
        check(inv.getItem(20).is(Items.SAND) && inBoxes(inv, Items.SAND) == 0, "always+allow stored an unlisted item");
        // shift-click respects the filter
        Inventory inv2 = fullInventory(3);
        prefs(player, false, 2, java.util.List.of("minecraft:diamond"));
        SimpleContainer chest = new SimpleContainer(54);
        chest.setItem(4, new ItemStack(Items.DIAMOND, 12));
        openChest(chest).clicked(4, 0, ContainerInput.QUICK_MOVE, player);
        check(chest.getItem(4).getCount() == 12 && inBoxes(inv2, Items.DIAMOND) == 0, "shift-click ignored the filter");
        dev.lumenmc.inventory.autoshulker.server.PlayerPrefs.forget(player);
        log("item filter OK");
    }

    private void filterLimit() {
        java.util.List<String> many = new java.util.ArrayList<>();
        for (int i = 0; i < 150; i++) many.add("test:item" + i);
        ServerConfig.get().maxFilterEntries = 10;
        prefs(player, false, 1, many);
        check(dev.lumenmc.inventory.autoshulker.server.PlayerPrefs.of(player).filter().entries().size() == 10, "server did not cut the filter list");
        ServerConfig.get().maxFilterEntries = dev.lumenmc.inventory.autoshulker.logic.ItemFilter.MAX_ENTRIES;
        dev.lumenmc.inventory.autoshulker.server.PlayerPrefs.forget(player);
        log("filter size limit OK");
    }

    /** A stack carrying another mod's custom_data marker, built without that mod. */
    private static ItemStack marked(Item base, String key, String value) {
        ItemStack s = new ItemStack(base);
        net.minecraft.nbt.CompoundTag t = new net.minecraft.nbt.CompoundTag();
        t.putString(key, value);
        s.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(t));
        s.set(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE, 1);
        return s;
    }

    private static int stacksInBoxes(Inventory inv) {
        int n = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack b = inv.getItem(i);
            if (ShulkerStore.isShulker(b)) for (ItemStack s : ShulkerStore.read(b)) if (!s.isEmpty()) n++;
        }
        return n;
    }

    /** A backpack, or anything carrying one, must never end up inside a shulker. */
    private void backpackNeverBoxed() {
        ItemStack bag = marked(Items.CHEST, "lumenbackpacks", "backpack");
        ItemStack chest = new ItemStack(Items.CHEST);
        chest.set(net.minecraft.core.component.DataComponents.CONTAINER,
                net.minecraft.world.item.component.ItemContainerContents.fromItems(java.util.List.of(bag.copy())));
        ItemStack bundle = new ItemStack(Items.BUNDLE);
        bundle.set(net.minecraft.core.component.DataComponents.BUNDLE_CONTENTS, new net.minecraft.world.item.component.BundleContents(
                java.util.List.of(net.minecraft.world.item.ItemStackTemplate.fromNonEmptyStack(chest))));
        String[] names = {"backpack", "chest holding a backpack", "bundle holding a chest with a backpack"};
        ItemStack[] cases = {bag, chest, bundle};
        for (int c = 0; c < cases.length; c++) {
            Inventory inv = fullInventory(5);
            dev.lumenmc.inventory.autoshulker.server.PlayerPrefs.forget(player);
            ItemStack in = cases[c].copy();
            check(!inv.add(in) && in.getCount() == 1 && stacksInBoxes(inv) == 0, "pickup boxed a " + names[c]);

            inv = fullInventory(5);
            inv.setItem(20, ItemStack.EMPTY);
            prefs(player, true, 0, java.util.List.of());
            inv.add(cases[c].copy());
            check(stacksInBoxes(inv) == 0 && !inv.getItem(20).isEmpty(), "always mode boxed a " + names[c]);

            inv = fullInventory(5);
            dev.lumenmc.inventory.autoshulker.server.PlayerPrefs.forget(player);
            SimpleContainer from = new SimpleContainer(54);
            from.setItem(4, cases[c].copy());
            openChest(from).clicked(4, 0, ContainerInput.QUICK_MOVE, player);
            check(stacksInBoxes(inv) == 0 && !from.getItem(4).isEmpty(), "shift-click boxed a " + names[c]);
        }
        dev.lumenmc.inventory.autoshulker.server.PlayerPrefs.forget(player);
        log("backpack never boxed checked");
    }

    /** Mirrors, markers and power items are their own type, not their vanilla base item. */
    private void specialItemsOwnType() {
        ItemStack[] special = {marked(Items.COMPASS, "lumenmirror", "magic_mirror"), marked(Items.ECHO_SHARD, "lumenmirror", "place_marker"),
                marked(Items.HEART_OF_THE_SEA, "lumenbackpacks", "power_magnet")};
        for (ItemStack sp : special) {
            Item base = sp.getItem();
            String id = BuiltInName.of(sp);
            Inventory inv = fullInventory(5);
            prefs(player, false, 1, java.util.List.of(id));
            ItemStack in = sp.copy();
            check(!inv.add(in) && stacksInBoxes(inv) == 0, "allow list of " + id + " matched the special item");
            prefs(player, false, 2, java.util.List.of(id));
            in = sp.copy();
            check(!inv.add(in) && stacksInBoxes(inv) == 0, "deny list of " + id + " no longer protects the special item");

            dev.lumenmc.inventory.autoshulker.server.PlayerPrefs.forget(player);
            inv = fullInventory(2, 6);
            ShulkerStore.insert(inv.getItem(2), new ItemStack(base, 1));
            check(inv.add(sp.copy()), "special item not stored in the free box " + id);
            check(ShulkerStore.holds(inv.getItem(6), sp) && !ShulkerStore.holds(inv.getItem(2), sp), "special item went into the " + id + " box");
            inv = fullInventory(2);
            ShulkerStore.insert(inv.getItem(2), new ItemStack(base, 1));
            in = sp.copy();
            check(!inv.add(in) && in.getCount() == 1, "the only box, dedicated to " + id + ", swallowed the special item");
        }
        dev.lumenmc.inventory.autoshulker.server.PlayerPrefs.forget(player);
        log("special items own type checked");
    }

    private void fuzz() {
        Random rnd = new Random(7);
        for (int round0 = 0; round0 < 200; round0++) {
            final int round = round0;
            Inventory inv = fullInventory(rnd.nextInt(36), rnd.nextInt(36));
            // random pre-existing box content that must never shrink
            Map<String, Long> boxBefore = boxCounts(inv);
            Map<String, Long> before = count(inv, null);
            Map<String, Long> extra = new TreeMap<>();
            for (int k = 0; k < 12; k++) {
                ItemStack in = new ItemStack(LOOT[rnd.nextInt(LOOT.length)], 1 + rnd.nextInt(60));
                int start = in.getCount();
                String key = BuiltInName.of(in);
                inv.add(in);
                // whatever was not absorbed counts as "dropped by the game": track the absorbed part
                int taken = start - in.getCount();
                if (taken > 0) extra.merge(key, (long) taken, Long::sum);
            }
            Map<String, Long> expected = new TreeMap<>(before);
            extra.forEach((k, v) -> expected.merge(k, v, Long::sum));
            check(expected.equals(count(inv, null)), "fuzz round " + round + " not conserved");
            Map<String, Long> boxAfter = boxCounts(inv);
            boxBefore.forEach((k, v) -> check(boxAfter.getOrDefault(k, 0L) >= v, "fuzz round " + round + " shrank box content " + k));
            for (int i = 0; i < 36; i++) {
                ItemStack b = inv.getItem(i);
                if (!ShulkerStore.isShulker(b)) continue;
                for (ItemStack s : ShulkerStore.read(b)) {
                    check(!ShulkerStore.isShulker(s), "nested shulker round " + round);
                    check(s.getCount() <= s.getMaxStackSize(), "oversized stack round " + round);
                }
            }
            if (failed) return;
        }
        log("fuzz 200 rounds OK");
    }

    private static final class BuiltInName {
        static String of(ItemStack s) { return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem()).toString(); }
    }

    private Map<String, Long> boxCounts(Inventory inv) {
        Map<String, Long> m = new TreeMap<>();
        for (int i = 0; i < 36; i++) {
            ItemStack b = inv.getItem(i);
            if (ShulkerStore.isShulker(b)) for (ItemStack s : ShulkerStore.read(b)) addTo(m, s);
        }
        return m;
    }

    private Map<String, Long> count(Inventory inv, SimpleContainer chest) {
        Map<String, Long> m = new TreeMap<>();
        for (int i = 0; i < inv.getContainerSize(); i++) add(m, inv.getItem(i));
        if (chest != null) for (int i = 0; i < chest.getContainerSize(); i++) add(m, chest.getItem(i));
        return m;
    }

    /** Counts a stack and, for shulkers, what is inside (the shulker itself is counted too). */
    private void add(Map<String, Long> m, ItemStack s) {
        if (s.isEmpty()) return;
        addTo(m, s);
        if (ShulkerStore.isShulker(s)) for (ItemStack in : ShulkerStore.read(s)) addTo(m, in);
    }

    private static void addTo(Map<String, Long> m, ItemStack s) {
        if (!s.isEmpty()) m.merge(BuiltInName.of(s), (long) s.getCount(), Long::sum);
    }

    void check(boolean ok, String msg) {
        if (!ok) fail(msg);
    }

    private void fail(String msg) {
        failed = true;
        System.out.println("[LumenAutoShulker test] FAIL: " + msg);
    }

    private static void log(String s) {
        System.out.println("[LumenAutoShulker test] " + s);
    }
}
