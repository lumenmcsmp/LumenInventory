package dev.lumenmc.inventory.chest;

import dev.lumenmc.inventory.chest.group.GroupMode;
import dev.lumenmc.inventory.chest.job.BinPlanner;
import dev.lumenmc.inventory.chest.job.ShulkerBin;
import dev.lumenmc.inventory.chest.job.StackPeeler;
import dev.lumenmc.inventory.core.ShulkerHandle;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/** Nothing may be lost or duplicated, whatever the inventory looks like. Counts items inside shulkers too. */
class ConservationTest {
    static {
        McBoot.boot(); // one JVM per test class here: boot before the constant below touches Items
    }

    private static final Item[] POOL = {Items.STONE, Items.DIRT, Items.OAK_LOG, Items.COBBLESTONE, Items.SAND, Items.GRAVEL};

    @BeforeAll
    static void boot() {
        McBoot.boot();
    }

    private static void add(Map<Item, Long> m, ItemStack s) {
        if (s.isEmpty()) return;
        m.merge(s.getItem(), (long) s.getCount(), Long::sum);
        ItemContainerContents c = s.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        net.minecraft.core.NonNullList<ItemStack> inner = net.minecraft.core.NonNullList.withSize(27, ItemStack.EMPTY);
        c.copyInto(inner);
        for (ItemStack in : inner) add(m, in);
    }

    private static Map<Item, Long> total(Container... cs) {
        Map<Item, Long> m = new HashMap<>();
        for (Container c : cs) for (int i = 0; i < c.getContainerSize(); i++) add(m, c.getItem(i));
        return m;
    }

    private static Map<Item, Long> total(List<ItemStack> l) {
        Map<Item, Long> m = new HashMap<>();
        l.forEach(s -> add(m, s));
        return m;
    }

    private static Map<Item, Long> plus(Map<Item, Long> a, Map<Item, Long> b) {
        Map<Item, Long> m = new HashMap<>(a);
        b.forEach((k, v) -> m.merge(k, v, Long::sum));
        return m;
    }

    /** Runs the same loop as OrganizeJob.moveStep: refresh, place a few stacks, write back, repeat. */
    private static List<ItemStack> run(SimpleContainer inv, SimpleContainer chest, GroupMode mode, boolean mix,
                                       Runnable betweenTicks) {
        return run(inv, null, chest, mode, mix, betweenTicks);
    }

    /** A backpack stand-in: shulkers addressed by slot, saved counter instead of a real backpack. */
    private static final class FakeBag {
        final SimpleContainer slots = new SimpleContainer(27);
        int saves;

        ShulkerHandle at(int slot) {
            return new ShulkerHandle() {
                @Override
                public ItemStack current() {
                    return slots.getItem(slot);
                }

                @Override
                public void saved() {
                    saves++;
                }
            };
        }
    }

    private static List<ItemStack> run(SimpleContainer inv, FakeBag bag, SimpleContainer chest, GroupMode mode, boolean mix,
                                       Runnable betweenTicks) {
        List<ItemStack> dropped = new ArrayList<>();
        List<ShulkerBin> bins = new ArrayList<>();
        for (int i = StackPeeler.FIRST_SLOT; i < StackPeeler.END_SLOT; i++) {
            if (ShulkerBin.isShulker(inv.getItem(i))) bins.add(new ShulkerBin(i, inv.getItem(i), mode));
        }
        if (bag != null) {
            for (int i = 0; i < 27; i++) {
                if (ShulkerBin.isShulker(bag.slots.getItem(i))) bins.add(new ShulkerBin(bag.at(i), mode));
            }
        }
        BinPlanner planner = new BinPlanner(bins, mode, mix);
        StackPeeler peeler = new StackPeeler(inv, bins, mode);
        planner.setExpander(peeler::peel);
        int slot = 0;
        while (slot < chest.getContainerSize()) {
            for (ShulkerBin b : bins) b.refresh(inv);
            for (int n = 0; n < 5 && slot < chest.getContainerSize(); n++, slot++) {
                ItemStack s = chest.getItem(slot);
                if (s.isEmpty()) continue;
                int before = s.getCount();
                ItemStack rest = planner.place(s);
                if (before - rest.getCount() > 0) chest.setItem(slot, rest.isEmpty() ? ItemStack.EMPTY : rest);
            }
            if (betweenTicks != null) betweenTicks.run();
            for (ShulkerBin b : bins) b.writeBack(inv, dropped::add);
        }
        return dropped;
    }

    private static SimpleContainer chest(Random r, int stacks) {
        SimpleContainer c = new SimpleContainer(54);
        for (int i = 0; i < stacks && i < 54; i++) {
            c.setItem(i, new ItemStack(POOL[r.nextInt(POOL.length)], 1 + r.nextInt(64)));
        }
        return c;
    }

    @Test
    void randomInventoriesNeverLoseOrDuplicate() {
        for (int seed = 0; seed < 300; seed++) {
            Random r = new Random(seed);
            SimpleContainer inv = new SimpleContainer(41);
            // junk everywhere (hotbar marked so we can check it stays untouched)
            for (int i = 0; i < 36; i++) {
                if (r.nextInt(3) == 0) inv.setItem(i, new ItemStack(Items.APPLE, 1 + r.nextInt(30)));
            }
            int loose = r.nextInt(4);
            for (int k = 0; k < loose; k++) inv.setItem(r.nextInt(36), new ItemStack(Items.SHULKER_BOX));
            int stacks = r.nextInt(3);
            for (int k = 0; k < stacks; k++) inv.setItem(r.nextInt(36), new ItemStack(Items.SHULKER_BOX, 2 + r.nextInt(62)));
            SimpleContainer chest = chest(r, 10 + r.nextInt(45));

            ItemStack[] hotbar = new ItemStack[9];
            for (int i = 0; i < 9; i++) hotbar[i] = inv.getItem(i).copy();
            Map<Item, Long> before = total(inv, chest);

            GroupMode mode = GroupMode.values()[r.nextInt(GroupMode.values().length)];
            List<ItemStack> dropped = run(inv, chest, mode, r.nextBoolean(), null);

            Map<Item, Long> after = plus(total(inv, chest), total(dropped));
            assertEquals(before, after, "seed " + seed);
            // shulkers that sat in the hotbar before may not be touched, and nothing new may land there
            for (int i = 0; i < 9; i++) {
                assertTrue(ItemStack.matches(hotbar[i], inv.getItem(i)), "hotbar slot " + i + " changed, seed " + seed);
            }
            for (int i = 36; i < 41; i++) assertTrue(inv.getItem(i).isEmpty());
        }
    }

    @Test
    void remainingStackStaysWhenNoFreeSlot() {
        SimpleContainer inv = new SimpleContainer(41);
        for (int i = 0; i < 36; i++) inv.setItem(i, new ItemStack(Items.APPLE, 5));
        inv.setItem(9, new ItemStack(Items.SHULKER_BOX, 10));
        inv.setItem(10, ItemStack.EMPTY); // one free slot only
        SimpleContainer chest = new SimpleContainer(54);
        for (int i = 0; i < 54; i++) chest.setItem(i, new ItemStack(Items.STONE, 64));
        Map<Item, Long> before = total(inv, chest);
        List<ItemStack> dropped = run(inv, chest, GroupMode.PER_ITEM, false, null);
        assertEquals(before, plus(total(inv, chest), total(dropped)));
        // 1 free slot -> one peeled shulker; the other 9 stay stacked in their slot
        assertEquals(9, inv.getItem(9).getCount());
        assertTrue(ShulkerBin.isShulker(inv.getItem(10)));
        assertTrue(dropped.isEmpty());
    }

    @Test
    void stackIsFullyUsedWhenThereIsRoom() {
        SimpleContainer inv = new SimpleContainer(41);
        inv.setItem(9, new ItemStack(Items.SHULKER_BOX, 3));
        SimpleContainer chest = new SimpleContainer(54);
        for (int i = 0; i < 54; i++) chest.setItem(i, new ItemStack(Items.STONE, 64));
        Map<Item, Long> before = total(inv, chest);
        List<ItemStack> dropped = run(inv, chest, GroupMode.PER_ITEM, false, null);
        assertEquals(before, plus(total(inv, chest), total(dropped)));
        int shulkers = 0;
        for (int i = 0; i < 41; i++) if (ShulkerBin.isShulker(inv.getItem(i))) shulkers++;
        assertEquals(3, shulkers);
        for (int i = 0; i < 9; i++) assertTrue(inv.getItem(i).isEmpty());
    }

    @Test
    void shulkerRemovedMidRunDropsInsteadOfVanishing() {
        SimpleContainer inv = new SimpleContainer(41);
        inv.setItem(12, new ItemStack(Items.SHULKER_BOX));
        SimpleContainer chest = new SimpleContainer(54);
        for (int i = 0; i < 20; i++) chest.setItem(i, new ItemStack(Items.STONE, 64));
        Map<Item, Long> before = total(inv, chest);
        ItemStack[] taken = new ItemStack[1];
        // the player takes the shulker out of the inventory between place and write-back
        List<ItemStack> dropped = run(inv, chest, GroupMode.PER_ITEM, false, () -> {
            if (taken[0] == null) {
                taken[0] = inv.getItem(12);
                inv.setItem(12, ItemStack.EMPTY);
            }
        });
        Map<Item, Long> after = plus(plus(total(inv, chest), total(dropped)), total(List.of(taken[0])));
        assertEquals(before, after);
        assertFalse(dropped.isEmpty());
    }

    @Test
    void backpackShulkersAreBinsAndNothingIsLost() {
        for (int seed = 0; seed < 300; seed++) {
            Random r = new Random(1000 + seed);
            SimpleContainer inv = new SimpleContainer(41);
            for (int i = 0; i < 36; i++) if (r.nextInt(3) == 0) inv.setItem(i, new ItemStack(Items.APPLE, 1 + r.nextInt(30)));
            for (int k = r.nextInt(3); k > 0; k--) inv.setItem(9 + r.nextInt(27), new ItemStack(Items.SHULKER_BOX));
            FakeBag bag = new FakeBag();
            int boxes = r.nextInt(6);
            for (int k = 0; k < boxes; k++) bag.slots.setItem(r.nextInt(24), new ItemStack(Items.SHULKER_BOX));
            // non-shulker clutter and a stack of empty shulkers inside the bag: must stay exactly as they are
            bag.slots.setItem(26, new ItemStack(Items.IRON_INGOT, 5));
            if (r.nextBoolean()) bag.slots.setItem(25, new ItemStack(Items.SHULKER_BOX, 7));
            ItemStack clutter = bag.slots.getItem(26).copy();
            ItemStack stackedCopy = bag.slots.getItem(25).copy();
            SimpleContainer chest = chest(r, 10 + r.nextInt(45));
            Map<Item, Long> before = total(inv, bag.slots, chest);

            GroupMode mode = GroupMode.values()[r.nextInt(GroupMode.values().length)];
            List<ItemStack> dropped = run(inv, bag, chest, mode, r.nextBoolean(), null);

            assertEquals(before, plus(total(inv, bag.slots, chest), total(dropped)), "seed " + seed);
            assertTrue(ItemStack.matches(clutter, bag.slots.getItem(26)), "bag clutter changed, seed " + seed);
            assertTrue(ItemStack.matches(stackedCopy, bag.slots.getItem(25)), "stacked shulkers in the bag were peeled, seed " + seed);
            for (int i = 0; i < 27; i++) {
                ItemStack s = bag.slots.getItem(i);
                if (ShulkerBin.isShulker(s)) assertEquals(1, s.getCount());
            }
        }
    }

    @Test
    void backpackShulkersFillAfterInventoryOnes() {
        SimpleContainer inv = new SimpleContainer(41);
        inv.setItem(9, new ItemStack(Items.SHULKER_BOX));
        FakeBag bag = new FakeBag();
        bag.slots.setItem(3, new ItemStack(Items.SHULKER_BOX));
        SimpleContainer chest = new SimpleContainer(54);
        for (int i = 0; i < 40; i++) chest.setItem(i, new ItemStack(Items.STONE, 64)); // more than one shulker (27)
        Map<Item, Long> before = total(inv, bag.slots, chest);
        List<ItemStack> dropped = run(inv, bag, chest, GroupMode.PER_ITEM, false, null);
        assertEquals(before, plus(total(inv, bag.slots, chest), total(dropped)));
        assertTrue(dropped.isEmpty());
        assertEquals(27 * 64L, total(inv).getOrDefault(Items.STONE, 0L), "inventory shulker fills first");
        assertEquals(13 * 64L, total(bag.slots).getOrDefault(Items.STONE, 0L), "the rest goes into the backpack shulker");
        assertTrue(bag.saves > 0, "the backpack was told to save");
        for (int i = 0; i < 54; i++) assertTrue(chest.getItem(i).isEmpty());
    }

    @Test
    void backpackShulkerRemovedMidRunDropsInsteadOfVanishing() {
        SimpleContainer inv = new SimpleContainer(41);
        FakeBag bag = new FakeBag();
        bag.slots.setItem(4, new ItemStack(Items.SHULKER_BOX));
        SimpleContainer chest = new SimpleContainer(54);
        for (int i = 0; i < 20; i++) chest.setItem(i, new ItemStack(Items.STONE, 64));
        Map<Item, Long> before = total(inv, bag.slots, chest);
        ItemStack[] taken = new ItemStack[1];
        List<ItemStack> dropped = run(inv, bag, chest, GroupMode.PER_ITEM, false, () -> {
            if (taken[0] == null) { // the player drags the shulker out of the backpack mid-tick
                taken[0] = bag.slots.getItem(4);
                bag.slots.setItem(4, ItemStack.EMPTY);
            }
        });
        assertEquals(before, plus(plus(total(inv, bag.slots, chest), total(dropped)), total(List.of(taken[0]))));
        assertFalse(dropped.isEmpty());
        assertEquals(0, bag.saves, "nothing may be written into the stale shulker");
    }
}
