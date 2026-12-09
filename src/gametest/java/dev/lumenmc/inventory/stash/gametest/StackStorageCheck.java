package dev.lumenmc.inventory.stash.gametest;

import dev.lumenmc.backpacks.BackpackData;
import dev.lumenmc.backpacks.BackpackLayout;
import dev.lumenmc.backpacks.ModItems;
import dev.lumenmc.backpacks.WornBackpack;
import dev.lumenmc.backpacks.api.Upgrade;
import dev.lumenmc.inventory.core.Shulkers;
import dev.lumenmc.inventory.stash.StashModule;
import dev.lumenmc.inventory.stash.StashPrefs;
import dev.lumenmc.inventory.stash.data.StashConfig;
import dev.lumenmc.inventory.stash.logic.StashService;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.levelgen.Heightmap;

/** Quick stack from the backpack and into shulker boxes: acceptance cases and an adversarial conservation fuzz. */
final class StackStorageCheck {
    private final ServerLevel level;
    private final ServerPlayer player;
    private boolean ok = true;
    private BlockPos base;
    private Container chest;

    StackStorageCheck(ServerLevel level, ServerPlayer player) {
        this.level = level;
        this.player = player;
    }

    boolean run() {
        int x = 5000, z = 5000;
        for (int cx = (x >> 4) - 1; cx <= (x >> 4) + 1; cx++)
            for (int cz = (z >> 4) - 1; cz <= (z >> 4) + 1; cz++) {
                level.setChunkForced(cx, cz, true);
                level.getChunk(cx, cz);
            }
        base = new BlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) + 1, z);
        level.setBlock(base, Blocks.CHEST.defaultBlockState(), 2);
        chest = (Container) level.getBlockEntity(base);
        player.setPos(x + 0.5, base.getY(), z + 3.5);
        player.containerMenu = player.inventoryMenu;
        StashConfig cfg = StashConfig.get();
        cfg.cooldownTicks = 0;
        cfg.shulkerExtract = true;
        cfg.fillEmptyShulkers = true;
        cfg.stackBackpack = true;
        cfg.stackHotbar = false;
        cfg.blacklist = new ArrayList<>();
        StashPrefs.setClient(player.getUUID(), null);

        backpackLoose();
        uniformBoxes();
        mixedAndEmptyBoxes();
        untouchables();
        inventoryShulkers();
        fuzz();

        WornBackpack.set(player, ItemStack.EMPTY);
        player.getInventory().clearContent();
        StashPrefs.setClient(player.getUUID(), null);
        log(ok ? "all passed" : "FAILED");
        return ok;
    }

    // ---- helpers ----

    private void reset() {
        chest.clearContent();
        player.getInventory().clearContent();
        WornBackpack.set(player, ItemStack.EMPTY);
    }

    private void stack(long locked) {
        StashModule.forgetCooldown(player.getUUID());
        StashModule.handle(player, StashService.STACK, locked, "");
    }

    static ItemStack box(Item item, ItemStack... inside) {
        ItemStack b = new ItemStack(item);
        if (inside.length > 0) b.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(inside)));
        return b;
    }

    static ItemStack box(ItemStack... inside) {
        return box(Items.SHULKER_BOX, inside);
    }

    private static ItemStack[] stacks(Item item, int n) {
        ItemStack[] out = new ItemStack[n];
        for (int i = 0; i < n; i++) out[i] = new ItemStack(item, item.getDefaultMaxStackSize());
        return out;
    }

    private static int held(ItemStack box, Item item) {
        int n = 0;
        for (ItemStack s : Shulkers.read(box)) if (s.is(item)) n += s.getCount();
        return n;
    }

    private static int loose(Container c, Item item) {
        int n = 0;
        for (int i = 0; i < c.getContainerSize(); i++) if (c.getItem(i).is(item)) n += c.getItem(i).getCount();
        return n;
    }

    private ItemStack wear(ItemStack... storage) {
        ItemStack bag = ModItems.backpack();
        List<ItemStack> in = BackpackData.read(bag);
        for (int i = 0; i < storage.length; i++) in.set(i, storage[i]);
        BackpackData.write(bag, in);
        WornBackpack.set(player, bag);
        return bag;
    }

    private ItemStack bagSlot(int i) {
        return BackpackData.read(WornBackpack.get(player)).get(i);
    }

    // ---- acceptance ----

    private void backpackLoose() {
        reset();
        chest.setItem(0, new ItemStack(Items.COBBLESTONE, 1));
        wear(new ItemStack(Items.COBBLESTONE, 30), new ItemStack(Items.EMERALD, 3));
        stack(0);
        check(loose(chest, Items.COBBLESTONE) == 31 && bagSlot(0).isEmpty(), "loose backpack item was not stored");
        check(bagSlot(1).is(Items.EMERALD) && bagSlot(1).getCount() == 3, "an item with no destination left the backpack");

        // switched off by the server, or by the player
        for (boolean byServer : new boolean[]{true, false}) {
            reset();
            chest.setItem(0, new ItemStack(Items.COBBLESTONE, 1));
            wear(new ItemStack(Items.COBBLESTONE, 30));
            if (byServer) StashConfig.get().stackBackpack = false;
            else StashPrefs.setClient(player.getUUID(), new StashPrefs.Choice(false, false));
            stack(0);
            check(bagSlot(0).getCount() == 30, "backpack was used while switched off, byServer=" + byServer);
            StashConfig.get().stackBackpack = true;
            StashPrefs.setClient(player.getUUID(), null);
        }

        // the server default "ignore the backpack" applies to a player who never chose, with exact conservation both ways
        for (boolean ignore : new boolean[]{true, false}) {
            reset();
            StashConfig.get().ignoreBackpackByDefault = ignore;
            chest.setItem(0, new ItemStack(Items.COBBLESTONE, 1));
            wear(new ItemStack(Items.COBBLESTONE, 30), new ItemStack(Items.EMERALD, 3));
            stack(0);
            StashConfig.get().ignoreBackpackByDefault = false;
            int inBag = bagSlot(0).getCount(), inChest = loose(chest, Items.COBBLESTONE);
            check(inBag + inChest == 31, "cobblestone not conserved, ignore=" + ignore);
            check(ignore ? inBag == 30 && inChest == 1 : inBag == 0 && inChest == 31, "default ignoreBackpackByDefault=" + ignore + " was not honoured");
            check(bagSlot(1).is(Items.EMERALD) && bagSlot(1).getCount() == 3, "emeralds lost, ignore=" + ignore);
        }

        // a carried backpack in a locked slot is left alone
        reset();
        chest.setItem(0, new ItemStack(Items.COBBLESTONE, 1));
        ItemStack bag = wear(new ItemStack(Items.COBBLESTONE, 30));
        WornBackpack.set(player, ItemStack.EMPTY);
        player.getInventory().setItem(20, bag);
        stack(1L << 20);
        check(BackpackData.read(player.getInventory().getItem(20)).get(0).getCount() == 30, "a locked backpack was emptied");
        stack(0);
        check(BackpackData.read(player.getInventory().getItem(20)).get(0).isEmpty(), "a carried backpack was not used");
    }

    private void uniformBoxes() {
        // poured empty into the partial box: the player keeps the empty box
        reset();
        chest.setItem(0, box(new ItemStack(Items.IRON_INGOT, 10)));
        wear(box(Items.DYED_SHULKER_BOX.red(), new ItemStack(Items.IRON_INGOT, 20)));
        stack(0);
        check(held(chest.getItem(0), Items.IRON_INGOT) == 30, "the partial box was not completed");
        check(bagSlot(0).is(Items.DYED_SHULKER_BOX.red()) && held(bagSlot(0), Items.IRON_INGOT) == 0, "the emptied box did not stay with the player");

        // more than the partial one takes: the rest goes whole
        reset();
        ItemStack[] almost = stacks(Items.IRON_INGOT, 26);
        chest.setItem(0, box(almost));
        wear(box(Items.DYED_SHULKER_BOX.red(), stacks(Items.IRON_INGOT, 3)));
        stack(0);
        check(held(chest.getItem(0), Items.IRON_INGOT) == 27 * 64, "the partial box is not full");
        check(chest.getItem(1).is(Items.DYED_SHULKER_BOX.red()) && held(chest.getItem(1), Items.IRON_INGOT) == 2 * 64, "the rest did not go whole");
        check(bagSlot(0).isEmpty(), "the box stayed behind");

        // no box there, only loose items: whole, never emptied into loose slots
        reset();
        chest.setItem(0, new ItemStack(Items.GOLD_INGOT, 1));
        wear(box(stacks(Items.GOLD_INGOT, 5)));
        stack(0);
        check(held(chest.getItem(1), Items.GOLD_INGOT) == 5 * 64 && loose(chest, Items.GOLD_INGOT) == 1, "uniform box was emptied");

        // no free slot: it stays, full
        reset();
        for (int i = 0; i < chest.getContainerSize(); i++) chest.setItem(i, new ItemStack(Items.GOLD_INGOT, 64));
        wear(box(stacks(Items.GOLD_INGOT, 5)));
        stack(0);
        check(held(bagSlot(0), Items.GOLD_INGOT) == 5 * 64, "a box with nowhere to go lost its contents");

        // same item, other components: not poured together
        reset();
        ItemStack named = new ItemStack(Items.BREAD, 5);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("special"));
        chest.setItem(0, box(new ItemStack(Items.BREAD, 5)));
        chest.setItem(1, named.copy());
        wear(box(named.copy()));
        stack(0);
        check(held(chest.getItem(0), Items.BREAD) == 5, "different components were mixed in a box");
        check(Shulkers.isShulker(chest.getItem(2)) && held(chest.getItem(2), Items.BREAD) == 5, "the named bread box did not go to its chest");
    }

    private void mixedAndEmptyBoxes() {
        // mixed box: contents go where they belong, the rest stays in it
        reset();
        chest.setItem(0, new ItemStack(Items.COBBLESTONE, 1));
        chest.setItem(1, box(new ItemStack(Items.DIRT, 1)));
        wear(box(new ItemStack(Items.COBBLESTONE, 40), new ItemStack(Items.DIRT, 30), new ItemStack(Items.EMERALD, 2)));
        stack(0);
        check(loose(chest, Items.COBBLESTONE) == 41 && held(chest.getItem(1), Items.DIRT) == 31, "mixed box was not shared out");
        check(held(bagSlot(0), Items.EMERALD) == 2 && held(bagSlot(0), Items.COBBLESTONE) == 0, "mixed box leftovers wrong");

        // empty boxes of the chest are filled before anything goes in loose
        reset();
        chest.setItem(0, new ItemStack(Items.SAND, 1));
        chest.setItem(1, box());
        player.getInventory().setItem(9, new ItemStack(Items.SAND, 64));
        stack(0);
        check(held(chest.getItem(1), Items.SAND) == 64 && loose(chest, Items.SAND) == 1, "empty chest box was not used");

        // a stack of empty boxes: one is taken off only with a free slot for it
        reset();
        chest.setItem(0, new ItemStack(Items.SAND, 1));
        chest.setItem(1, stackedEmpty(5));
        player.getInventory().setItem(9, new ItemStack(Items.SAND, 64));
        stack(0);
        check(chest.getItem(1).getCount() == 4, "stack of empties: " + chest.getItem(1).getCount());
        check(Shulkers.isShulker(chest.getItem(2)) && held(chest.getItem(2), Items.SAND) == 64, "peeled box not filled");
        reset();
        for (int i = 0; i < chest.getContainerSize(); i++) chest.setItem(i, new ItemStack(Items.SAND, 60));
        chest.setItem(1, stackedEmpty(5));
        player.getInventory().setItem(9, new ItemStack(Items.SAND, 64));
        stack(0);
        check(chest.getItem(1).getCount() == 5, "peeled a box with no free slot");

        // unstackables do not take a box each
        reset();
        chest.setItem(0, new ItemStack(Items.IRON_SWORD));
        chest.setItem(1, box());
        player.getInventory().setItem(9, new ItemStack(Items.IRON_SWORD));
        stack(0);
        check(held(chest.getItem(1), Items.IRON_SWORD) == 0 && loose(chest, Items.IRON_SWORD) == 2, "a sword opened a box");

        // stacked potions (LumenStackablePotions): kinds are not mixed in one stack
        reset();
        ItemStack water = PotionContents.createItemStack(Items.POTION, Potions.WATER);
        ItemStack heal = PotionContents.createItemStack(Items.POTION, Potions.HEALING);
        chest.setItem(0, box(water.copy()));
        player.getInventory().setItem(9, water.copyWithCount(Math.min(8, water.getMaxStackSize())));
        player.getInventory().setItem(10, heal.copy());
        stack(0);
        for (ItemStack in : Shulkers.read(chest.getItem(0)))
            check(in.isEmpty() || ItemStack.isSameItemSameComponents(in, water) && in.getCount() <= in.getMaxStackSize(), "potions mixed: " + in);
    }

    private static ItemStack stackedEmpty(int n) {
        ItemStack s = new ItemStack(Items.SHULKER_BOX);
        if (s.getMaxStackSize() < n) throw new IllegalStateException("LumenStackableShulkers is not loaded");
        s.setCount(n);
        return s;
    }

    private static ItemStack tagged(Item base, String key, String value) {
        ItemStack s = new ItemStack(base);
        CompoundTag tag = new CompoundTag();
        tag.putString(key, value);
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return s;
    }

    private void untouchables() {
        reset();
        ItemStack mirror = tagged(Items.ECHO_SHARD, "lumenmirror", "magic_mirror");
        chest.setItem(0, mirror.copy());
        chest.setItem(1, new ItemStack(Items.IRON_PICKAXE));
        chest.setItem(2, new ItemStack(Items.SPIDER_EYE));
        chest.setItem(3, new ItemStack(Items.COMPASS));
        chest.setItem(4, box());
        ItemStack bag = wear(mirror.copy(), box(mirror.copy()), box());
        List<ItemStack> in = BackpackData.read(bag);
        in.set(BackpackLayout.TOOL_SLOT, new ItemStack(Items.IRON_PICKAXE));
        in.set(BackpackLayout.ABILITY_SLOT, new ItemStack(Items.SPIDER_EYE));
        BackpackData.write(bag, in);
        dev.lumenmc.backpacks.power.Powers.setOn(bag, Upgrade.AUTOSWITCH.id(), true);
        player.getInventory().setItem(9, box()); // the player's empty box
        player.getInventory().setItem(10, stackedEmpty(3));
        stack(0);
        check(ItemStack.matches(bagSlot(0), mirror), "a mirror left the backpack");
        check(Shulkers.read(bagSlot(1)).get(0).is(Items.ECHO_SHARD), "a box with a mirror was moved or emptied");
        check(bagSlot(2).is(Items.SHULKER_BOX), "an empty backpack box was donated");
        check(bagSlot(BackpackLayout.TOOL_SLOT).is(Items.IRON_PICKAXE) && bagSlot(BackpackLayout.ABILITY_SLOT).is(Items.SPIDER_EYE)
                && dev.lumenmc.backpacks.power.Powers.isOn(WornBackpack.get(player), Upgrade.AUTOSWITCH.id()), "a tool, ability slot or power switch was touched");
        check(player.getInventory().getItem(9).is(Items.SHULKER_BOX) && player.getInventory().getItem(10).getCount() == 3,
                "the player's empty boxes were donated");
    }

    private void inventoryShulkers() {
        reset();
        chest.setItem(0, new ItemStack(Items.COBBLESTONE, 1));
        player.getInventory().setItem(9, box(new ItemStack(Items.COBBLESTONE, 40)));
        stack(0);
        check(held(player.getInventory().getItem(9), Items.COBBLESTONE) == 40, "inventory box used with the option off");
        StashPrefs.setClient(player.getUUID(), new StashPrefs.Choice(true, true));
        stack(1L << 9);
        check(held(player.getInventory().getItem(9), Items.COBBLESTONE) == 40, "a locked box was used");
        stack(0);
        check(loose(chest, Items.COBBLESTONE) + loose(player.getInventory(), Items.COBBLESTONE) == 1
                && held(chest.getItem(1), Items.COBBLESTONE) == 40, "inventory box not stored with the option on");
        StashPrefs.setClient(player.getUUID(), null);
    }

    // ---- fuzz ----

    private static final Item[] TYPES = {Items.COBBLESTONE, Items.DIRT, Items.SAND, Items.IRON_INGOT, Items.BREAD, Items.ENDER_PEARL};
    private static final Item[] BOXES = {Items.SHULKER_BOX, Items.DYED_SHULKER_BOX.red(), Items.DYED_SHULKER_BOX.blue()};

    private ItemStack thing(Random rnd) {
        int r = rnd.nextInt(14);
        if (r == 0) {
            ItemStack s = new ItemStack(Items.IRON_PICKAXE);
            s.setDamageValue(rnd.nextInt(3));
            return s;
        }
        if (r == 1) {
            ItemStack s = new ItemStack(Items.BREAD, 1 + rnd.nextInt(64));
            s.set(DataComponents.CUSTOM_NAME, Component.literal("n" + rnd.nextInt(2)));
            return s;
        }
        if (r == 2) return tagged(Items.ECHO_SHARD, "lumenmirror", "magic_mirror");
        if (r == 3) return PotionContents.createItemStack(Items.POTION, rnd.nextBoolean() ? Potions.WATER : Potions.HEALING);
        Item it = TYPES[rnd.nextInt(TYPES.length)];
        ItemStack s = new ItemStack(it);
        s.setCount(1 + rnd.nextInt(s.getMaxStackSize()));
        return s;
    }

    private ItemStack randomBox(Random rnd) {
        Item color = BOXES[rnd.nextInt(BOXES.length)];
        int kind = rnd.nextInt(5);
        if (kind == 0) return box(color);
        ItemStack[] in = new ItemStack[27];
        Arrays.fill(in, ItemStack.EMPTY);
        ItemStack one = thing(rnd);
        int n = kind == 1 ? 27 : 1 + rnd.nextInt(kind == 2 ? 27 : 6);
        for (int i = 0; i < n; i++) in[rnd.nextInt(27)] = kind >= 3 ? thing(rnd) : one.copyWithCount(kind == 1 ? one.getMaxStackSize() : 1 + rnd.nextInt(one.getMaxStackSize()));
        return box(color, in);
    }

    private ItemStack anything(Random rnd, int emptyChance) {
        int r = rnd.nextInt(20);
        if (r < emptyChance) return ItemStack.EMPTY;
        if (r < emptyChance + 4) return randomBox(rnd);
        if (r == emptyChance + 4) {
            ItemStack s = new ItemStack(BOXES[rnd.nextInt(BOXES.length)]);
            s.setCount(Math.min(1 + rnd.nextInt(8), s.getMaxStackSize()));
            return s;
        }
        return thing(rnd);
    }

    /** Item and component totals, looking inside boxes and backpacks; a box counts as itself plus its contents. */
    static void deep(Map<String, Long> m, ItemStack s) {
        if (s.isEmpty()) return;
        if (BackpackData.isBackpack(s)) {
            m.merge("BACKPACK", (long) s.getCount(), Long::sum);
            for (ItemStack in : BackpackData.read(s)) deep(m, in);
        } else if (Shulkers.isShulkerItem(s)) {
            ItemStack bare = s.copy();
            bare.remove(DataComponents.CONTAINER);
            m.merge("BOX " + s.getItem() + bare.getComponentsPatch(), (long) s.getCount(), Long::sum);
            for (ItemStack in : Shulkers.read(s)) deep(m, in);
        } else {
            m.merge(s.getItem() + "" + s.getComponentsPatch(), (long) s.getCount(), Long::sum);
        }
    }

    private Map<String, Long> totals(List<Container> all) {
        Map<String, Long> m = new TreeMap<>();
        for (Container c : all) for (int i = 0; i < c.getContainerSize(); i++) deep(m, c.getItem(i));
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) deep(m, player.getInventory().getItem(i));
        deep(m, WornBackpack.get(player));
        return m;
    }

    private static String text(ItemStack s) {
        if (!Shulkers.isShulkerItem(s)) return s.toString() + s.getComponentsPatch();
        StringBuilder sb = new StringBuilder(s.getCount() + "[");
        for (ItemStack in : Shulkers.read(s)) sb.append(text(in)).append(',');
        return sb.append(']').toString();
    }

    private void checkStack(ItemStack s, boolean inChest, int run) {
        check(s.getCount() <= s.getMaxStackSize(), "run " + run + ": stack over limit " + s);
        if (inChest) check(!BackpackData.isBackpack(s), "run " + run + ": backpack in a chest");
        if (!Shulkers.isShulkerItem(s)) return;
        for (ItemStack in : Shulkers.read(s)) {
            check(!Shulkers.isShulkerItem(in) && !BackpackData.isBackpack(in), "run " + run + ": nested container");
            check(in.getCount() <= in.getMaxStackSize(), "run " + run + ": inner stack over limit");
        }
    }

    private void fuzz() {
        BlockPos barrel = base.offset(3, 0, 0), shulker = base.offset(5, 0, 0), dl = base.offset(-4, 0, 0);
        level.setBlock(barrel, Blocks.BARREL.defaultBlockState(), 2);
        level.setBlock(shulker, Blocks.SHULKER_BOX.defaultBlockState(), 2);
        level.setBlock(dl, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH).setValue(ChestBlock.TYPE, ChestType.LEFT), 2);
        level.setBlock(dl.east(), Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH).setValue(ChestBlock.TYPE, ChestType.RIGHT), 2);
        List<Container> all = List.of(chest, (Container) level.getBlockEntity(barrel), (Container) level.getBlockEntity(shulker),
                (Container) level.getBlockEntity(dl), (Container) level.getBlockEntity(dl.east()));
        StashConfig cfg = StashConfig.get();
        Random rnd = new Random(20261208);
        var inv = player.getInventory();
        int runs = 600, changed = 0;
        for (int run = 0; run < runs && ok; run++) {
            reset();
            cfg.shulkerExtract = rnd.nextInt(5) != 0;
            cfg.fillEmptyShulkers = rnd.nextInt(5) != 0;
            cfg.stackHotbar = rnd.nextBoolean();
            cfg.blacklist = rnd.nextInt(4) == 0 ? new ArrayList<>(List.of("minecraft:dirt")) : new ArrayList<>();
            boolean pack = rnd.nextInt(5) != 0, invBoxes = rnd.nextBoolean();
            StashPrefs.setClient(player.getUUID(), new StashPrefs.Choice(pack, invBoxes));
            for (Container c : all) {
                int empty = 2 + rnd.nextInt(14);
                for (int i = 0; i < c.getContainerSize(); i++) {
                    ItemStack s = anything(rnd, empty);
                    if (c.canPlaceItem(i, s) && !(level.getBlockEntity(shulker) == c && Shulkers.isShulkerItem(s))) c.setItem(i, s);
                    else c.setItem(i, ItemStack.EMPTY);
                }
            }
            for (int i = 0; i < 36; i++) inv.setItem(i, anything(rnd, 6));
            ItemStack[] storage = new ItemStack[54];
            for (int i = 0; i < storage.length; i++) storage[i] = anything(rnd, 8);
            ItemStack bag = wear(storage);
            List<ItemStack> in = BackpackData.read(bag);
            in.set(BackpackLayout.TOOL_SLOT, new ItemStack(Items.IRON_PICKAXE));
            in.set(BackpackLayout.ABILITY_SLOT, new ItemStack(Items.SPIDER_EYE));
            BackpackData.write(bag, in);
            if (rnd.nextBoolean()) { // carried instead of worn
                WornBackpack.set(player, ItemStack.EMPTY);
                inv.setItem(35, bag);
            }
            long locked = rnd.nextLong() & rnd.nextLong() & ((1L << 36) - 1);

            Map<String, Long> before = totals(all);
            String[] invBefore = new String[36];
            for (int i = 0; i < 36; i++) invBefore[i] = text(inv.getItem(i));
            String whole = layout(all);
            stack(locked);
            Map<String, Long> after = totals(all);
            check(after.equals(before), "run " + run + ": items not conserved\n" + diff(before, after) + "\n" + diff(after, before));
            if (!layout(all).equals(whole)) changed++;
            ItemStack now = WornBackpack.get(player).isEmpty() ? inv.getItem(35) : WornBackpack.get(player);
            check(BackpackData.isBackpack(now), "run " + run + ": the backpack moved");
            check(BackpackData.read(now).get(BackpackLayout.TOOL_SLOT).is(Items.IRON_PICKAXE)
                    && BackpackData.read(now).get(BackpackLayout.ABILITY_SLOT).is(Items.SPIDER_EYE), "run " + run + ": backpack side slots touched");
            for (int i = 0; i < 36; i++) {
                if (BackpackData.isBackpack(inv.getItem(i))) continue;
                boolean protectedSlot = (locked & (1L << i)) != 0 || (!cfg.stackHotbar && i < 9)
                        || !invBoxes && Shulkers.isShulkerItem(inv.getItem(i));
                if (protectedSlot) check(text(inv.getItem(i)).equals(invBefore[i]), "run " + run + ": slot " + i + " changed");
                checkStack(inv.getItem(i), false, run);
            }
            for (Container c : all) for (int i = 0; i < c.getContainerSize(); i++) checkStack(c.getItem(i), true, run);
        }
        cfg.shulkerExtract = true;
        cfg.fillEmptyShulkers = true;
        cfg.stackHotbar = false;
        cfg.blacklist = new ArrayList<>();
        check(changed > runs / 2, "fuzz barely exercised: " + changed);
        log("fuzz " + runs + " runs, " + changed + " changed something");
    }

    private static String layout(List<Container> all) {
        StringBuilder sb = new StringBuilder();
        for (Container c : all) for (int i = 0; i < c.getContainerSize(); i++) sb.append(text(c.getItem(i))).append(';');
        return sb.toString();
    }

    private static String diff(Map<String, Long> a, Map<String, Long> b) {
        StringBuilder sb = new StringBuilder();
        for (String k : a.keySet()) if (!a.get(k).equals(b.get(k))) sb.append(k).append(' ').append(a.get(k)).append("->").append(b.get(k)).append("; ");
        return sb.toString();
    }

    private void check(boolean condition, String message) {
        if (!condition) {
            ok = false;
            log("CHECK FAILED: " + message);
        }
    }

    private static void log(String s) {
        System.out.println("[StackStorageCheck] " + s);
    }
}
