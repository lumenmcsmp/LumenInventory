package dev.lumenmc.inventory.autoshulker.gametest;

import dev.lumenmc.inventory.autoshulker.logic.ItemFilter;
import dev.lumenmc.inventory.autoshulker.logic.ShulkerStore;
import dev.lumenmc.inventory.autoshulker.net.PrefsPayload;
import dev.lumenmc.inventory.autoshulker.server.PlayerPrefs;
import dev.lumenmc.inventory.autoshulker.server.ServerConfig;
import dev.lumenmc.backpacks.BackpackAccess;
import dev.lumenmc.backpacks.BackpackMenu;
import dev.lumenmc.backpacks.Config;
import dev.lumenmc.backpacks.ModItems;
import dev.lumenmc.backpacks.WornBackpack;
import dev.lumenmc.backpacks.api.ItemContainerView;
import dev.lumenmc.backpacks.api.ItemContainers;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Server test with BOTH mods loaded: shulkers inside the worn LumenBackpacks backpack. Only created when that mod is present. */
final class BackpackTests {
    private ServerPlayer p;
    private final BiConsumer<Boolean, String> check;

    BackpackTests(ServerPlayer p, BiConsumer<Boolean, String> check) {
        this.p = p;
        this.check = check;
    }

    private void ok(boolean c, String m) { check.accept(c, "backpack: " + m); }

    /** Full inventory (no shulkers), a worn backpack holding {@code bagBoxes} empty shulkers, plus inventory shulkers at the given slots. */
    private Inventory setup(int bagBoxes, int... invBoxes) {
        Inventory inv = p.getInventory();
        inv.clearContent();
        WornBackpack.set(p, ItemStack.EMPTY);
        Item[] fill = {Items.COBBLESTONE, Items.STONE, Items.OAK_LOG, Items.SAND, Items.GRAVEL};
        for (int i = 0; i < 36; i++) inv.setItem(i, new ItemStack(fill[i % fill.length], 64));
        for (int s : invBoxes) inv.setItem(s, new ItemStack(Items.SHULKER_BOX));
        Config.INSTANCE.overflow.enabled = false; // LumenBackpacks 0.11+ would keep what does not fit; these tests are about the shulkers
        ServerConfig c = ServerConfig.get();
        c.enabled = true; c.autoPickup = true; c.shiftClick = true; c.useBackpackShulkers = true; c.backpackFirst = false;
        c.disabledDimensions.clear();
        PlayerPrefs.forget(p);
        ItemStack bag = ModItems.backpack();
        WornBackpack.set(p, bag);
        ItemContainerView view = ItemContainers.backpacksOf(p).get(0);
        for (int i = 0; i < bagBoxes; i++) {
            ItemStack rest = view.insert(new ItemStack(Items.SHULKER_BOX));
            ok(rest.isEmpty(), "could not put a shulker in the backpack");
        }
        return inv;
    }

    private int inBag(Item item) {
        int n = 0;
        for (ItemContainerView s : ItemContainers.shulkersInBackpacks(p)) n += s.count(st -> st.is(item));
        return n;
    }

    private int inBox(int slot, Item item) {
        int n = 0;
        for (ItemStack s : ShulkerStore.read(p.getInventory().getItem(slot))) if (s.is(item)) n += s.getCount();
        return n;
    }

    /** Count of an item in inventory, inventory shulkers and bag shulkers (conservation check). */
    private int total(Item item) {
        int n = inBag(item);
        Inventory inv = p.getInventory();
        for (int i = 0; i < 36; i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(item)) n += s.getCount();
            if (ShulkerStore.isShulker(s)) n += inBox(i, item);
        }
        return n;
    }

    void run() {
        pickupIntoBag();
        inventoryFirstThenConfigurable();
        holderInBagWins();
        switchOff();
        filterAndAlways();
        carriedBackpackUsed();
        fullBagShulkerKeepsRemainder();
        noBackpackNoChange();
        // a FakePlayer cannot open menus, so the window case uses a player with a (dummy) connection
        ServerPlayer fake = p;
        p = realPlayer(fake);
        try { highSlotShulkers(); } finally { p.getInventory().clearContent(); WornBackpack.set(p, ItemStack.EMPTY); p = fake; }
        System.out.println("[LumenAutoShulker test] backpack shulkers OK");
        WornBackpack.set(p, ItemStack.EMPTY);
        p.getInventory().clearContent();
    }

    private void pickupIntoBag() {
        Inventory inv = setup(1);
        int before = total(Items.DIRT);
        ItemStack in = new ItemStack(Items.DIRT, 40);
        ok(inv.add(in) && in.isEmpty(), "pickup not absorbed");
        ok(inBag(Items.DIRT) == 40, "bag shulker holds " + inBag(Items.DIRT));
        ok(total(Items.DIRT) == before + 40, "not conserved");
        // the change really reached the worn backpack stack (re-read through a fresh view)
        ok(ItemContainers.backpacksOf(p).get(0).children().get(0).count(s -> s.is(Items.DIRT)) == 40, "not saved in the backpack");
        ok(ItemContainers.backpacksOf(p).get(0).count(s -> s.is(Items.DIRT)) == 0, "dirt landed loose in the backpack");
    }

    private void inventoryFirstThenConfigurable() {
        Inventory inv = setup(1, 3);
        inv.add(new ItemStack(Items.DIRT, 10));
        ok(inBox(3, Items.DIRT) == 10 && inBag(Items.DIRT) == 0, "inventory shulker should come first");
        ServerConfig.get().backpackFirst = true;
        inv.add(new ItemStack(Items.APPLE, 10));
        ok(inBag(Items.APPLE) == 10 && inBox(3, Items.APPLE) == 0, "backpackFirst ignored");
        ServerConfig.get().backpackFirst = false;
    }

    private void holderInBagWins() {
        Inventory inv = setup(1, 3);
        ItemContainers.shulkersInBackpacks(p).get(0).insert(new ItemStack(Items.DIAMOND, 2));
        inv.add(new ItemStack(Items.DIAMOND, 5));
        ok(inBag(Items.DIAMOND) == 7 && inBox(3, Items.DIAMOND) == 0, "shulker already holding the item should win");
    }

    private void switchOff() {
        Inventory inv = setup(1);
        ServerConfig.get().useBackpackShulkers = false;
        ItemStack in = new ItemStack(Items.DIRT, 5);
        ok(!inv.add(in) && in.getCount() == 5 && inBag(Items.DIRT) == 0, "useBackpackShulkers=false still stored");
        ServerConfig.get().useBackpackShulkers = true;
    }

    private void filterAndAlways() {
        Inventory inv = setup(1);
        PlayerPrefs.set(p, new PrefsPayload(true, true, false, 0L, false, new ItemFilter(2, List.of("minecraft:diamond"))));
        ItemStack d = new ItemStack(Items.DIAMOND, 4);
        ok(!inv.add(d) && d.getCount() == 4 && inBag(Items.DIAMOND) == 0, "deny list ignored for bag shulker");
        ok(inv.add(new ItemStack(Items.DIRT, 4)) && inBag(Items.DIRT) == 4, "deny list blocked an allowed item");
        inv.setItem(20, ItemStack.EMPTY);
        PlayerPrefs.set(p, new PrefsPayload(true, true, false, 0L, true, new ItemFilter(0, List.of())));
        inv.add(new ItemStack(Items.SAND, 6));
        ok(inBag(Items.SAND) == 6 && inv.getItem(20).isEmpty(), "always mode did not use the bag shulker");
        PlayerPrefs.forget(p);
    }

    /** A backpack that is carried, not worn, is used too (even in a locked slot: the lock keeps it in place). */
    private void carriedBackpackUsed() {
        Inventory inv = setup(0);
        WornBackpack.set(p, ItemStack.EMPTY);
        ItemStack carried = ModItems.backpack();
        inv.setItem(30, carried);
        ItemContainers.viewOf(carried).orElseThrow().insert(new ItemStack(Items.SHULKER_BOX));
        PlayerPrefs.set(p, new PrefsPayload(true, true, true, 1L << 30));
        ItemStack in = new ItemStack(Items.DIRT, 5);
        ok(inv.add(in) && in.isEmpty(), "carried backpack not used");
        ok(inBag(Items.DIRT) == 5 && total(Items.DIRT) == 5, "carried backpack: " + inBag(Items.DIRT));
        ok(inv.getItem(30) == carried, "the carried backpack moved");
        PlayerPrefs.forget(p);
    }

    private void fullBagShulkerKeepsRemainder() {
        Inventory inv = setup(1);
        ItemContainerView box = ItemContainers.shulkersInBackpacks(p).get(0);
        for (int i = 0; i < 27; i++) box.insert(new ItemStack(Items.STONE, 64));
        int before = total(Items.STONE);
        ItemStack in = new ItemStack(Items.DIRT, 9);
        ok(!inv.add(in) && in.getCount() == 9, "full bag shulker took items");
        ok(total(Items.STONE) == before && before >= 27 * 64, "bag shulker content changed");
    }

    private void noBackpackNoChange() {
        Inventory inv = setup(1);
        WornBackpack.set(p, ItemStack.EMPTY);
        ItemStack in = new ItemStack(Items.DIRT, 5);
        ok(!inv.add(in) && in.getCount() == 5, "nothing worn but items were stored");
    }

    private static ServerPlayer realPlayer(ServerPlayer like) {
        var server = like.level().getServer();
        ServerPlayer sp = new ServerPlayer(server, server.overworld(), new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "HighBag"),
                net.minecraft.server.level.ClientInformation.createDefault());
        new net.minecraft.server.network.ServerGamePacketListenerImpl(server,
                new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND), sp,
                net.minecraft.server.network.CommonListenerCookie.createInitial(sp.getGameProfile(), false));
        return sp;
    }

    /** 108-slot backpack: 60 filler stacks first so the two shulkers sit at slots 60 and 61 (above the old 54 limit). */
    private Inventory highSetup() {
        Config.INSTANCE.storageSlots = 108;
        Inventory inv = setup(0);
        ItemContainerView bag = ItemContainers.backpacksOf(p).get(0);
        ok(bag.size() >= 108, "108-slot backpack reports size " + bag.size());
        for (int i = 0; i < 60; i++) ok(bag.insert(new ItemStack(Items.COBBLESTONE, 64)).isEmpty(), "filler " + i);
        // set(), not insert(): empty boxes stack with LumenStackableShulkers and these must be two boxes
        bag.set(60, new ItemStack(Items.SHULKER_BOX));
        bag.set(61, new ItemStack(Items.SHULKER_BOX));
        return inv;
    }

    private void highSlotShulkers() {
        try {
            Inventory inv = highSetup();
            ok(ItemContainers.shulkersInBackpacks(p).size() == 2, "shulkers above slot 54 not seen: " + ItemContainers.shulkersInBackpacks(p).size());
            var link = dev.lumenmc.inventory.core.backpack.BackpackBridge.shulkers(p);
            link.begin();
            ok(link.handles().size() == 2, "the bridge missed high shulkers");
            int dirt = total(Items.DIRT);
            ItemStack in = new ItemStack(Items.DIRT, 100);
            ok(inv.add(in) && in.isEmpty(), "high: pickup not absorbed");
            ok(inBag(Items.DIRT) == 100 && total(Items.DIRT) == dirt + 100, "high: not conserved (worn, closed)");
            ok(ItemContainers.backpacksOf(p).get(0).count(s -> s.is(Items.DIRT)) == 0, "high: dirt loose in backpack");

            // worn + window open + scrolled to the end
            ok(BackpackAccess.openWorn(p), "could not open the worn backpack");
            BackpackMenu m = BackpackAccess.openMenu(p);
            ok(m != null && m.totalStorageSlots() == 108, "window size");
            ok(m.scrollTo(m.maxScroll()) && m.scrollRow() == m.maxScroll(), "scroll failed");
            int apples = total(Items.APPLE);
            ItemStack a = new ItemStack(Items.APPLE, 64);
            ok(inv.add(a) && a.isEmpty(), "high: pickup with window open not absorbed");
            ok(inBag(Items.APPLE) == 64 && total(Items.APPLE) == apples + 64, "high: not conserved (window open, scrolled)");
            ok(inBag(Items.DIRT) == 100, "high: dirt changed while window open");
            // the open window and the stack agree
            int seen = 0;
            for (int i = 0; i < m.totalStorageSlots(); i++) {
                ItemStack st = m.container().getItem(i);
                if (st.getItem() == Items.SHULKER_BOX) seen++;
            }
            ok(seen == 2, "window view lost the shulkers: " + seen);
            m.scrollTo(0);
            ItemStack b = new ItemStack(Items.SAND, 30);
            ok(inv.add(b) && b.isEmpty() && inBag(Items.SAND) == 30, "high: pickup after scrolling back");
            p.closeContainer();
            ok(inBag(Items.DIRT) == 100 && inBag(Items.APPLE) == 64 && inBag(Items.SAND) == 30, "high: lost items on close");

            // config lowered: a full backpack is never trimmed, high shulkers keep working
            Config.INSTANCE.storageSlots = 54;
            ok(ItemContainers.shulkersInBackpacks(p).size() == 2, "high: shulkers lost after lowering config");
            ItemStack c = new ItemStack(Items.DIRT, 10);
            ok(inv.add(c) && c.isEmpty() && inBag(Items.DIRT) == 110, "high: pickup after lowering config");
        } finally {
            Config.INSTANCE.storageSlots = 54;
            p.closeContainer();
        }
    }
}
