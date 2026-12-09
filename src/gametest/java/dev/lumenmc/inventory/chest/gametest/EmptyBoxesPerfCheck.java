package dev.lumenmc.inventory.chest.gametest;

import dev.lumenmc.backpacks.BackpackData;
import dev.lumenmc.backpacks.BackpackLayout;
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
import net.minecraft.world.level.block.Blocks;

import java.util.Random;
import java.util.function.Consumer;

/**
 * Regression for "it hangs with empty shulker boxes in the backpack": a backpack near its size cap, many empty boxes in it and
 * stacks the cap refuses. Every refusal used to re-encode the whole backpack once per empty box (and twice), so one organize run
 * took tens of seconds of server thread. Now each stack costs a few encodes, whatever the number of boxes.
 */
final class EmptyBoxesPerfCheck {
    private static final Item[] KINDS = {Items.PAPER, Items.STICK, Items.BONE, Items.FLINT, Items.FEATHER, Items.COAL, Items.CLAY_BALL, Items.SLIME_BALL};
    private static final long BUDGET_MS = 1000;

    private final ServerPlayer p;
    private final Consumer<String> fail;

    EmptyBoxesPerfCheck(ServerPlayer p, Consumer<String> fail) {
        this.p = p;
        this.fail = fail;
    }

    void run() {
        ServerLevel level = (ServerLevel) p.level();
        BlockPos center = StressSupport.groundCenter(level, 3200, 3200);
        p.setPos(center.getX() + 0.5, center.getY(), center.getZ() + 0.5);
        p.closeContainer();
        p.getInventory().clearContent();
        NonNullList<ItemStack> items = NonNullList.withSize(BackpackLayout.TOTAL, ItemStack.EMPTY);
        for (int i = 0; i < 40; i++) items.set(i, new ItemStack(Items.SHULKER_BOX));
        for (int i = 0; i < 3; i++) items.set(40 + i, heavy(Items.PAPER, 100 + i));      // ~900 KB: close to the cap
        ItemStack bag = ModItems.backpack();
        BackpackData.write(bag, items);
        WornBackpack.set(p, bag);
        BlockPos at = center.offset(1, 0, 0);
        level.setBlock(at, Blocks.CHEST.defaultBlockState(), 2);
        Container chest = (Container) level.getBlockEntity(at);
        chest.clearContent();
        for (int i = 0; i < KINDS.length; i++) chest.setItem(i, heavy(KINDS[i], i)); // the cap refuses all of them
        int micros = ModConfig.get().maxMicrosPerTick;
        ModConfig.get().maxMicrosPerTick = 5_000_000;
        long total = 0, worst = 0;
        OrganizeJob job = new OrganizeJob(p, new OrganizeJob.Options(GroupMode.PER_ITEM, 2, false, ItemMatcher.NONE, ItemMatcher.NONE), r -> {});
        for (int i = 0; i < 200 && !job.isFinished(); i++) {
            long t = System.nanoTime();
            job.tick();
            long dt = System.nanoTime() - t;
            total += dt;
            worst = Math.max(worst, dt);
        }
        ModConfig.get().maxMicrosPerTick = micros;
        System.out.println("[ServerStressTest] empty boxes in a near-cap backpack: job " + total / 1_000_000 + " ms, worst tick " + worst / 1_000_000 + " ms");
        if (!job.isFinished()) fail.accept("empty boxes perf: job did not finish");
        if (total / 1_000_000 > BUDGET_MS) fail.accept("empty boxes perf: the job took " + total / 1_000_000 + " ms (budget " + BUDGET_MS + ")");
        level.setBlock(at, Blocks.AIR.defaultBlockState(), 2);
        p.getInventory().clearContent();
        WornBackpack.set(p, ItemStack.EMPTY);
    }

    private static ItemStack heavy(Item item, int seed) {
        byte[] noise = new byte[110_000];
        new Random(seed).nextBytes(noise);
        CompoundTag t = new CompoundTag();
        t.putByteArray("noise", noise);
        ItemStack s = new ItemStack(item);
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
        return s;
    }
}
