package dev.lumenmc.inventory.chest.gametest;

import dev.lumenmc.backpacks.BackpackData;
import dev.lumenmc.backpacks.BackpackLayout;
import dev.lumenmc.backpacks.BackpackSize;
import dev.lumenmc.backpacks.ModItems;
import dev.lumenmc.backpacks.WornBackpack;
import dev.lumenmc.inventory.chest.data.ModConfig;
import dev.lumenmc.inventory.chest.filter.ItemMatcher;
import dev.lumenmc.inventory.chest.group.GroupMode;
import dev.lumenmc.inventory.chest.job.OrganizeJob;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Blocks;

import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

/** LumenBackpacks 0.4.2 size cap: filling the shulkers inside a backpack never grows it past 1,000,000 bytes. */
final class BackpackCapCheck {
    private static final Item[] KINDS = {Items.PAPER, Items.STICK, Items.BONE, Items.FLINT, Items.FEATHER};

    private final ServerPlayer fake;
    private final Consumer<String> fail;

    BackpackCapCheck(ServerPlayer fake, Consumer<String> fail) {
        this.fake = fake;
        this.fail = fail;
    }

    void run() {
        ServerLevel level = (ServerLevel) fake.level();
        BlockPos center = StressSupport.groundCenter(level, 3000, 3000);
        BlockPos at = center.offset(1, 0, 0);
        fake.setPos(center.getX() + 0.5, center.getY(), center.getZ() + 0.5);
        int micros = ModConfig.get().maxMicrosPerTick;
        ModConfig.get().maxMicrosPerTick = 5_000_000; // everything in one tick: shulkers of one backpack share the budget
        for (boolean open : new boolean[] {false, true}) {
            String tag = open ? "cap (open backpack): " : "cap: ";

            // five heavy item types, five shulkers: only three fit under the cap, the light stack still goes in
            ServerPlayer p = open ? BackpackStress.menuPlayer(level.getServer(), fake) : fake;
            ItemStack bag = bag(p, open, 6, List.of());
            Container chest = chest(level, at);
            for (int i = 0; i < 5; i++) chest.setItem(i, heavy(KINDS[i], i));
            chest.setItem(5, new ItemStack(Items.COBBLESTONE, 64));
            organize(p, GroupMode.PER_ITEM);
            check(size(bag) <= BackpackSize.MAX_BYTES, tag + "backpack grew to " + size(bag));
            check(stacks(chest) == 2, tag + "two heavy stacks stay in the chest, got " + stacks(chest));
            check(stacks(chest) + boxed(bag) == 6, tag + "lost or duplicated: " + stacks(chest) + " + " + boxed(bag));

            // already over the cap: stacks can still be topped up, nothing new and heavy goes in
            ItemStack box = new ItemStack(Items.SHULKER_BOX);
            box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.STONE, 10))));
            bag = bag(p, open, 0, List.of(box, heavy(Items.PAPER, 10), heavy(Items.PAPER, 11), heavy(Items.PAPER, 12), heavy(Items.PAPER, 13)));
            long before = size(bag);
            chest = chest(level, at);
            chest.setItem(0, new ItemStack(Items.STONE, 20));
            chest.setItem(1, heavy(Items.STONE, 14));
            organize(p, GroupMode.MIXED);
            check(chest.getItem(0).isEmpty() && !chest.getItem(1).isEmpty(), tag + "over-cap: merge only, chest holds " + chest.getItem(0) + " / " + chest.getItem(1));
            check(size(bag) <= before + 8, tag + "over-cap backpack grew by " + (size(bag) - before));
            p.closeContainer();
        }
        ModConfig.get().maxMicrosPerTick = micros;
        level.setBlock(at, Blocks.AIR.defaultBlockState(), 2);
        fake.getInventory().clearContent();
        WornBackpack.set(fake, ItemStack.EMPTY);
    }

    private ItemStack bag(ServerPlayer p, boolean open, int boxes, List<ItemStack> first) {
        p.closeContainer();
        p.getInventory().clearContent();
        ItemStack bag = ModItems.backpack();
        NonNullList<ItemStack> items = NonNullList.withSize(BackpackLayout.TOTAL, ItemStack.EMPTY);
        for (int i = 0; i < first.size(); i++) items.set(i, first.get(i));
        for (int i = 0; i < boxes; i++) items.set(first.size() + i, new ItemStack(Items.SHULKER_BOX));
        BackpackData.write(bag, items);
        WornBackpack.set(p, bag);
        if (open && !dev.lumenmc.backpacks.BackpackAccess.openWorn(p)) throw new IllegalStateException("could not open the worn backpack");
        return bag;
    }

    private static Container chest(ServerLevel level, BlockPos at) {
        level.setBlock(at, Blocks.CHEST.defaultBlockState(), 2);
        Container c = (Container) level.getBlockEntity(at);
        c.clearContent();
        return c;
    }

    private void organize(ServerPlayer p, GroupMode mode) {
        OrganizeJob job = new OrganizeJob(p, new OrganizeJob.Options(mode, 2, false, ItemMatcher.NONE, ItemMatcher.NONE), r -> {});
        for (int i = 0; i < 100 && !job.isFinished(); i++) job.tick();
        check(job.isFinished(), "cap: job did not finish");
    }

    private static ItemStack heavy(Item item, int seed) {
        byte[] noise = new byte[300_000];
        new Random(seed).nextBytes(noise);
        CompoundTag t = new CompoundTag();
        t.putByteArray("noise", noise);
        ItemStack s = new ItemStack(item);
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
        return s;
    }

    private static long size(ItemStack bag) {
        return BackpackSize.total(BackpackData.read(bag));
    }

    private static int stacks(Container c) {
        int n = 0;
        for (int i = 0; i < c.getContainerSize(); i++) if (!c.getItem(i).isEmpty()) n++;
        return n;
    }

    /** Stacks inside the backpack's shulkers. */
    private static int boxed(ItemStack bag) {
        int n = 0;
        for (ItemStack s : BackpackData.read(bag)) n += (int) s.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItemCopyStream().count();
        return n;
    }

    private void check(boolean ok, String what) {
        if (!ok) fail.accept(what);
    }
}
