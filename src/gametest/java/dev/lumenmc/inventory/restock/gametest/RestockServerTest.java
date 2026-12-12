package dev.lumenmc.inventory.restock.gametest;

import dev.lumenmc.backpacks.BackpackData;
import dev.lumenmc.backpacks.ModItems;
import dev.lumenmc.backpacks.WornBackpack;
import dev.lumenmc.inventory.core.Shulkers;
import dev.lumenmc.inventory.restock.AutoRestock;
import dev.lumenmc.inventory.restock.RestockModule;
import dev.lumenmc.inventory.restock.RestockSettings;
import dev.lumenmc.inventory.tidyup.server.LockMasks;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;

/** Headless dedicated-server test of AutoRestock with the real LumenBackpacks. Exits 0 or 1. */
public class RestockServerTest implements ModInitializer {
    private int ticks;
    private final List<String> failures = new ArrayList<>();
    private ServerPlayer player;
    private Inventory inv;

    @Override
    public void onInitialize() {
        if (!"restock".equals(System.getProperty("lumeninventory.servertest"))) return;
        ServerTickEvents.END_SERVER_TICK.register(this::tick);
    }

    private void check(boolean ok, String what) {
        if (!ok) {
            failures.add(what);
            System.out.println("[LumenInventory test] FAIL: " + what);
        }
    }

    private void tick(MinecraftServer server) {
        if (++ticks != 40) return;
        try {
            player = FakePlayer.get(server.overworld());
            player.setPos(100.5, 100, 100.5);
            inv = player.getInventory();
            for (int cx = 3; cx <= 9; cx++)
                for (int cz = 3; cz <= 9; cz++) {
                    player.level().setChunkForced(cx, cz, true);
                    player.level().getChunk(cx, cz);
                }
            run(server);
        } catch (Throwable t) {
            t.printStackTrace();
            failures.add("exception " + t);
        }
        System.out.println("[LumenInventory test] restock suite: " + (failures.isEmpty() ? "PASSED" : "FAILED " + failures.size()));
        Runtime.getRuntime().halt(failures.isEmpty() ? 0 : 1);
    }

    /** Fresh inventory, no locks, no backpack, these settings; then a first look so the next tick can compare. */
    private RestockSettings start() {
        inv.clearContent();
        WornBackpack.set(player, ItemStack.EMPTY);
        LockMasks.remove(player.getUUID());
        AutoRestock.forget(player.getUUID());
        RestockSettings s = new RestockSettings();
        RestockModule.setClient(player.getUUID(), s);
        return s;
    }

    private void look() {
        AutoRestock.tickPlayer(player);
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

    private int count(Item item) {
        return inv.countItem(item);
    }

    private static ItemStack potion() {
        ItemStack p = new ItemStack(Items.POTION);
        p.set(DataComponents.POTION_CONTENTS, new PotionContents(Potions.HEALING));
        return p;
    }

    private void run(MinecraftServer server) {
        // inventory first, then the shulker in it; a hotbar shulker counts too
        start();
        inv.setItem(0, new ItemStack(Items.COBBLESTONE, 1));
        inv.setItem(20, new ItemStack(Items.COBBLESTONE, 10));
        inv.setItem(8, box(new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.COBBLESTONE, 64)));
        look();
        inv.getItem(0).shrink(1);
        look();
        check(inv.getItem(0).getCount() == 64, "refilled to a full stack: " + inv.getItem(0));
        check(inv.getItem(20).isEmpty(), "the loose stack went first");
        check(inBox(inv.getItem(8), Items.COBBLESTONE) == 128 - 54, "the rest came out of the shulker: " + inBox(inv.getItem(8), Items.COBBLESTONE));

        // locked target, locked source
        start();
        inv.setItem(1, new ItemStack(Items.DIRT, 1));
        inv.setItem(2, new ItemStack(Items.SAND, 1));
        inv.setItem(10, new ItemStack(Items.DIRT, 5));
        inv.setItem(11, box(new ItemStack(Items.SAND, 5)));
        LockMasks.set(player.getUUID(), 1L << 1 | 1L << 11);
        look();
        inv.getItem(1).shrink(1);
        inv.getItem(2).shrink(1);
        look();
        check(inv.getItem(1).isEmpty() && inv.getItem(10).getCount() == 5, "locked hotbar slot left alone");
        check(inv.getItem(2).isEmpty() && inBox(inv.getItem(11), Items.SAND) == 5, "locked shulker left alone");

        // moving the last item elsewhere, or dropping it, is not using it
        start();
        inv.setItem(0, new ItemStack(Items.TORCH, 1));
        inv.setItem(1, new ItemStack(Items.APPLE, 1));
        inv.setItem(10, box(new ItemStack(Items.TORCH, 5), new ItemStack(Items.APPLE, 5)));
        look();
        inv.setItem(15, inv.removeItemNoUpdate(0));
        var thrown = player.drop(inv.removeItemNoUpdate(1), true, net.minecraft.util.Prediction.SERVER_ONLY); // thrown from the hand, like Q
        check(thrown != null && !player.level().getEntitiesOfClass(thrown.getClass(), player.getBoundingBox().inflate(4)).isEmpty(), "the dropped item is not in the world");
        look();
        check(inv.getItem(0).isEmpty(), "moved item was replaced");
        check(inv.getItem(1).isEmpty(), "dropped item was replaced");

        // backpack and its shulker, in the order the player chose
        RestockSettings s = start();
        s.sources = new ArrayList<>(List.of("backpack_shulkers", "backpack", "inventory"));
        ItemStack bag = ModItems.backpack();
        List<ItemStack> in = BackpackData.read(bag);
        in.set(0, new ItemStack(Items.STONE, 64));
        in.set(1, box(new ItemStack(Items.STONE, 20)));
        BackpackData.write(bag, in);
        WornBackpack.set(player, bag);
        inv.setItem(0, new ItemStack(Items.STONE, 1));
        inv.setItem(12, new ItemStack(Items.STONE, 7));
        look();
        inv.getItem(0).shrink(1);
        look();
        List<ItemStack> after = BackpackData.read(WornBackpack.get(player));
        check(inv.getItem(0).getCount() == 64, "from the backpack: " + inv.getItem(0));
        check(inBox(after.get(1), Items.STONE) == 0 && after.get(0).getCount() == 20 && inv.getItem(12).getCount() == 7,
                "order shulkers, backpack, inventory: " + inBox(after.get(1), Items.STONE) + "/" + after.get(0).getCount());

        // threshold
        s = start();
        s.threshold = 8;
        inv.setItem(3, new ItemStack(Items.BREAD, 9));
        inv.setItem(10, box(new ItemStack(Items.BREAD, 40)));
        look();
        inv.getItem(3).shrink(1);
        look();
        check(inv.getItem(3).getCount() == 48 && inBox(inv.getItem(10), Items.BREAD) == 0, "topped up at the threshold: " + inv.getItem(3));

        // drinking the last potion: the bottle moves out of the way
        start();
        inv.setItem(4, potion());
        inv.setItem(10, box(potion()));
        look();
        inv.setItem(4, inv.getItem(4).finishUsingItem(player.level(), player));
        check(inv.getItem(4).is(Items.GLASS_BOTTLE), "drinking leaves a bottle: " + inv.getItem(4));
        look();
        check(inv.getItem(4).is(Items.POTION) && count(Items.GLASS_BOTTLE) == 1, "potion replaced, bottle kept: " + inv.getItem(4));

        // ...and with no room for the bottle nothing moves
        start();
        for (int i = 0; i < 36; i++) inv.setItem(i, new ItemStack(Items.DIRT, 64));
        inv.setItem(4, potion());
        inv.setItem(10, box(potion()));
        look();
        inv.setItem(4, new ItemStack(Items.GLASS_BOTTLE));
        look();
        check(inv.getItem(4).is(Items.GLASS_BOTTLE) && inBox(inv.getItem(10), Items.POTION) == 1, "full inventory: bottle stays, potion stays");

        // an emptied water bucket stays in hand
        start();
        inv.setItem(0, new ItemStack(Items.WATER_BUCKET));
        inv.setItem(10, new ItemStack(Items.WATER_BUCKET));
        look();
        inv.setItem(0, new ItemStack(Items.BUCKET));
        look();
        check(inv.getItem(0).is(Items.BUCKET) && inv.getItem(10).is(Items.WATER_BUCKET), "water bucket was swapped away: " + inv.getItem(0));

        // broken tool: replaced by the same item, unless tools are off; categories and exclusions
        s = start();
        ItemStack spare = new ItemStack(Items.IRON_PICKAXE);
        spare.setDamageValue(30);
        inv.setItem(0, new ItemStack(Items.IRON_PICKAXE));
        inv.setItem(10, box(new ItemStack(Items.DIAMOND_PICKAXE), spare));
        look();
        inv.setItem(0, ItemStack.EMPTY);
        look();
        check(inv.getItem(0).is(Items.IRON_PICKAXE) && inv.getItem(0).getDamageValue() == 30, "tool replaced by the same item: " + inv.getItem(0));
        check(inBox(inv.getItem(10), Items.DIAMOND_PICKAXE) == 1, "not by another tool");

        s = start();
        s.tools = false;
        s.excludedItems = new ArrayList<>(List.of("minecraft:cobblestone"));
        inv.setItem(0, new ItemStack(Items.IRON_PICKAXE));
        inv.setItem(1, new ItemStack(Items.COBBLESTONE, 1));
        inv.setItem(10, box(new ItemStack(Items.IRON_PICKAXE), new ItemStack(Items.COBBLESTONE, 5)));
        look();
        inv.setItem(0, ItemStack.EMPTY);
        inv.setItem(1, ItemStack.EMPTY);
        look();
        check(inv.getItem(0).isEmpty() && inv.getItem(1).isEmpty(), "tools off and excluded items are left alone");

        // totems are never restocked, whatever the settings say (the backpack's totem power handles the off hand)
        s = start();
        s.offhand = true;
        inv.setItem(0, new ItemStack(Items.TOTEM_OF_UNDYING));
        inv.setItem(Inventory.SLOT_OFFHAND, new ItemStack(Items.TOTEM_OF_UNDYING));
        inv.setItem(10, new ItemStack(Items.TOTEM_OF_UNDYING));
        inv.setItem(11, box(new ItemStack(Items.TOTEM_OF_UNDYING)));
        look();
        inv.setItem(0, ItemStack.EMPTY);
        inv.setItem(Inventory.SLOT_OFFHAND, ItemStack.EMPTY);
        look();
        check(inv.getItem(0).isEmpty() && inv.getItem(Inventory.SLOT_OFFHAND).isEmpty(), "totems are not restocked: " + inv.getItem(0));
        check(inv.getItem(10).is(Items.TOTEM_OF_UNDYING) && inBox(inv.getItem(11), Items.TOTEM_OF_UNDYING) == 1, "totems stay put");

        // off hand only when asked
        for (boolean offhand : new boolean[] {false, true}) {
            s = start();
            s.offhand = offhand;
            inv.setItem(Inventory.SLOT_OFFHAND, new ItemStack(Items.TORCH, 1));
            inv.setItem(10, new ItemStack(Items.TORCH, 30));
            look();
            inv.getItem(Inventory.SLOT_OFFHAND).shrink(1);
            look();
            check(inv.getItem(Inventory.SLOT_OFFHAND).getCount() == (offhand ? 30 : 0), "off hand " + offhand + ": " + inv.getItem(Inventory.SLOT_OFFHAND));
            check(count(Items.TORCH) == 30, "off hand conserved");
        }

        // a player without the mod: server defaults, changed with the command
        start();
        RestockModule.setClient(player.getUUID(), null);
        server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), "lumen autorestock off");
        check(!RestockModule.effective(player).enabled, "/autorestock off");
        server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), "lumen autorestock on");
        server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), "lumen autorestock threshold 3");
        check(RestockModule.effective(player).enabled && RestockModule.effective(player).threshold == 3, "/autorestock on and threshold");
        inv.setItem(0, new ItemStack(Items.COBBLESTONE, 1));
        inv.setItem(20, new ItemStack(Items.COBBLESTONE, 10));
        look();
        inv.getItem(0).shrink(1);
        look();
        check(inv.getItem(0).getCount() == 10, "vanilla player restocked: " + inv.getItem(0));

        // the server switch wins over the player
        s = start();
        RestockModule.SERVER.get().enabled = false;
        check(!RestockModule.effective(player).enabled, "server switch off");
        RestockModule.SERVER.get().enabled = true;
    }
}
