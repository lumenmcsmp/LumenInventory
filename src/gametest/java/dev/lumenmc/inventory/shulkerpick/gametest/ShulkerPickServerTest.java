package dev.lumenmc.inventory.shulkerpick.gametest;

import dev.lumenmc.backpacks.BackpackData;
import dev.lumenmc.backpacks.ModItems;
import dev.lumenmc.backpacks.WornBackpack;
import dev.lumenmc.inventory.core.Shulkers;
import dev.lumenmc.inventory.shulkerpick.ShulkerPick;
import dev.lumenmc.inventory.shulkerpick.ShulkerPick.Result;
import dev.lumenmc.inventory.shulkerpick.ShulkerPickModule;
import dev.lumenmc.inventory.shulkerpick.ShulkerPickSettings;
import dev.lumenmc.inventory.tidyup.server.LockMasks;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.NonNullList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Headless dedicated-server test of the shulker pick (the server half of the Litematica hook). Exits 0 or 1. */
public class ShulkerPickServerTest implements ModInitializer {
    private int ticks;
    private final List<String> failures = new ArrayList<>();
    private ServerPlayer player;
    private Inventory inv;

    @Override
    public void onInitialize() {
        if (!"shulkerpick".equals(System.getProperty("lumeninventory.servertest"))) return;
        ServerTickEvents.END_SERVER_TICK.register(this::tick);
    }

    private void check(boolean ok, String what) {
        System.out.println("[LumenInventory test] " + (ok ? "ok   " : "FAIL ") + what);
        if (!ok) failures.add(what);
    }

    private void tick(MinecraftServer server) {
        if (++ticks != 40) return;
        try {
            player = FakePlayer.get(server.overworld());
            player.setPos(100.5, 100, 100.5);
            inv = player.getInventory();
            run();
        } catch (Throwable t) {
            t.printStackTrace();
            failures.add("exception " + t);
        }
        System.out.println("[LumenInventory test] shulkerpick suite: " + (failures.isEmpty() ? "PASSED" : "FAILED " + failures.size()));
        Runtime.getRuntime().halt(failures.isEmpty() ? 0 : 1);
    }

    private void start() {
        inv.clearContent();
        WornBackpack.set(player, ItemStack.EMPTY);
        LockMasks.remove(player.getUUID());
        ShulkerPick.forget(player.getUUID());
        ShulkerPickModule.SERVER.get().enabled = true;
        ShulkerPickModule.SERVER.get().sources = new ArrayList<>(ShulkerPickSettings.ALL_SOURCES);
    }

    private static ItemStack box(ItemStack... contents) {
        ItemStack box = new ItemStack(Items.SHULKER_BOX);
        NonNullList<ItemStack> items = Shulkers.read(box);
        for (int i = 0; i < contents.length; i++) items.set(i, contents[i]);
        Shulkers.write(box, items);
        return box;
    }

    private static int inBox(ItemStack box, Item item) {
        return Shulkers.read(box).stream().filter(s -> s.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    private Result pick(int slot, Item item) {
        ShulkerPick.forget(player.getUUID());
        return ShulkerPick.handle(player, slot, new ItemStack(item));
    }

    private void run() {
        // a stack comes out of a shulker in the inventory into an empty hotbar slot; the box keeps the rest
        start();
        inv.setItem(20, box(new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.COBBLESTONE, 36)));
        check(pick(0, Items.COBBLESTONE) == Result.DONE, "request served");
        check(inv.getItem(0).is(Items.COBBLESTONE) && inv.getItem(0).getCount() == 64, "one full stack in the hotbar: " + inv.getItem(0));
        check(inBox(inv.getItem(20), Items.COBBLESTONE) == 36, "the box keeps the rest: " + inBox(inv.getItem(20), Items.COBBLESTONE));
        check(inv.getItem(20).is(Items.SHULKER_BOX), "the box itself stays where it was");

        // asking again for a full slot takes nothing
        check(pick(0, Items.COBBLESTONE) == Result.DONE && inBox(inv.getItem(20), Items.COBBLESTONE) == 36, "a full slot is left alone");

        // a partial stack of the same item is topped up
        start();
        inv.setItem(3, new ItemStack(Items.COBBLESTONE, 10));
        inv.setItem(20, box(new ItemStack(Items.COBBLESTONE, 64)));
        pick(3, Items.COBBLESTONE);
        check(inv.getItem(3).getCount() == 64 && inBox(inv.getItem(20), Items.COBBLESTONE) == 10, "topped up from 10 to 64");

        // another item in the slot moves to the inventory first
        start();
        inv.setItem(2, new ItemStack(Items.DIRT, 5));
        inv.setItem(20, box(new ItemStack(Items.COBBLESTONE, 30)));
        check(pick(2, Items.COBBLESTONE) == Result.DONE, "served over another item");
        check(inv.getItem(2).is(Items.COBBLESTONE) && inv.getItem(2).getCount() == 30, "cobblestone in the slot: " + inv.getItem(2));
        check(inv.countItem(Items.DIRT) == 5, "the displaced dirt is still in the inventory: " + inv.countItem(Items.DIRT));

        // no room for the displaced stack: nothing moves, nothing is taken
        start();
        inv.setItem(2, new ItemStack(Items.DIRT, 5));
        for (int i = 0; i < 36; i++) if (i != 2 && i != 20) inv.setItem(i, new ItemStack(Items.DIAMOND_SWORD));
        inv.setItem(20, box(new ItemStack(Items.COBBLESTONE, 30)));
        check(pick(2, Items.COBBLESTONE) == Result.NO_ROOM, "no room is reported");
        check(inv.getItem(2).is(Items.DIRT) && inv.getItem(2).getCount() == 5 && inBox(inv.getItem(20), Items.COBBLESTONE) == 30, "nothing changed");

        // nothing to take: the inventory is untouched
        start();
        inv.setItem(2, new ItemStack(Items.DIRT, 5));
        inv.setItem(20, box(new ItemStack(Items.STONE, 30)));
        check(pick(2, Items.COBBLESTONE) == Result.NOT_FOUND, "not found");
        check(inv.getItem(2).is(Items.DIRT) && inBox(inv.getItem(20), Items.STONE) == 30, "nothing moved");

        // locked hotbar slot and locked box
        start();
        inv.setItem(20, box(new ItemStack(Items.COBBLESTONE, 30)));
        LockMasks.set(player.getUUID(), 1L << 4);
        check(pick(4, Items.COBBLESTONE) == Result.LOCKED && inv.getItem(4).isEmpty(), "a locked hotbar slot is refused");
        LockMasks.set(player.getUUID(), 1L << 20);
        check(pick(4, Items.COBBLESTONE) == Result.NOT_FOUND && inBox(inv.getItem(20), Items.COBBLESTONE) == 30, "a locked box is never opened");

        // the target slot never serves as a source: a box in the target slot is moved, not opened
        start();
        inv.setItem(1, box(new ItemStack(Items.COBBLESTONE, 30)));
        check(pick(1, Items.COBBLESTONE) == Result.NOT_FOUND && inBox(inv.getItem(1), Items.COBBLESTONE) == 30, "the box in the target slot is untouched");

        // the cooldown and the switch
        start();
        inv.setItem(20, box(new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.COBBLESTONE, 64)));
        ShulkerPick.forget(player.getUUID());
        check(ShulkerPick.handle(player, 0, new ItemStack(Items.COBBLESTONE)) == Result.DONE, "first request");
        check(ShulkerPick.handle(player, 1, new ItemStack(Items.COBBLESTONE)) == Result.TOO_SOON && inv.getItem(1).isEmpty(), "second one in the same tick waits");
        ShulkerPickModule.SERVER.get().enabled = false;
        check(pick(1, Items.COBBLESTONE) == Result.DISABLED && inv.getItem(1).isEmpty(), "switched off by the server");

        // bad requests
        start();
        inv.setItem(20, box(new ItemStack(Items.COBBLESTONE, 30)));
        check(pick(9, Items.COBBLESTONE) == Result.REFUSED && pick(-1, Items.COBBLESTONE) == Result.REFUSED, "slots outside the hotbar are refused");
        ShulkerPick.forget(player.getUUID());
        check(ShulkerPick.handle(player, 0, ItemStack.EMPTY) == Result.REFUSED, "an empty request is refused");

        // the backpack: loose items and the shulker boxes inside it, in the configured order
        start();
        ItemStack bag = ModItems.backpack();
        List<ItemStack> in = BackpackData.read(bag);
        in.set(0, new ItemStack(Items.OAK_PLANKS, 40));
        in.set(1, box(new ItemStack(Items.OAK_PLANKS, 64)));
        BackpackData.write(bag, in);
        WornBackpack.set(player, bag);
        check(pick(0, Items.OAK_PLANKS) == Result.DONE && inv.getItem(0).getCount() == 64, "from the backpack: " + inv.getItem(0));
        List<ItemStack> after = BackpackData.read(WornBackpack.get(player));
        check(after.get(0).getCount() == 0 || after.get(0).isEmpty(), "loose backpack items first: " + after.get(0));
        check(inBox(after.get(1), Items.OAK_PLANKS) == 40, "then the box in the backpack: " + inBox(after.get(1), Items.OAK_PLANKS));
        ShulkerPickModule.SERVER.get().sources = new ArrayList<>(List.of("inventory_shulkers"));
        inv.setItem(0, ItemStack.EMPTY);
        check(pick(0, Items.OAK_PLANKS) == Result.NOT_FOUND, "the backpack can be left out by the server");
    }
}
