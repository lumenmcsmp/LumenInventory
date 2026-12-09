package dev.lumenmc.inventory.chest.gametest;

import dev.lumenmc.inventory.chest.data.ModConfig;
import dev.lumenmc.inventory.chest.filter.ItemMatcher;
import dev.lumenmc.inventory.chest.group.GroupMode;
import dev.lumenmc.inventory.chest.job.OrganizeJob;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Blocks;

import java.util.function.Consumer;

/**
 * The player moves a shulker out of its slot while a job runs, and the box peeled off a stack lands in that same slot: the job
 * must keep ONE working copy of it, or the second write would erase what the first one stored.
 */
final class PeelSameSlotCheck {
    private PeelSameSlotCheck() {}

    static void run(ServerPlayer p, Consumer<String> fail) {
        ServerLevel level = (ServerLevel) p.level();
        BlockPos center = StressSupport.groundCenter(level, 3100, 3100);
        p.setPos(center.getX() + 0.5, center.getY(), center.getZ() + 0.5);
        Inventory inv = p.getInventory();
        inv.clearContent();
        inv.setItem(9, new ItemStack(Items.SHULKER_BOX));
        inv.setItem(10, new ItemStack(Items.SHULKER_BOX, 4));
        BlockPos[] at = {center.offset(1, 0, 0), center.offset(1, 0, 2)};
        for (BlockPos b : at) {
            level.setBlock(b, Blocks.CHEST.defaultBlockState(), 2);
            Container c = (Container) level.getBlockEntity(b);
            for (int i = 0; i < 27; i++) c.setItem(i, new ItemStack(Items.STONE, 64));
        }
        int micros = ModConfig.get().maxMicrosPerTick, stacks = ModConfig.get().maxStacksPerTick;
        ModConfig.get().maxMicrosPerTick = 5_000_000;
        ModConfig.get().maxStacksPerTick = 1;
        OrganizeJob job = new OrganizeJob(p, new OrganizeJob.Options(GroupMode.MIXED, 3, false, ItemMatcher.NONE, ItemMatcher.NONE), r -> {});
        for (int i = 0; i < 100 && inside(inv.getItem(9)) == 0; i++) job.tick();
        inv.setItem(30, inv.getItem(9));
        inv.setItem(9, ItemStack.EMPTY);
        job.tick(); // peels a box into the slot just freed
        ModConfig.get().maxStacksPerTick = 1000;
        for (int i = 0; i < 100 && !job.isFinished(); i++) job.tick();
        ModConfig.get().maxMicrosPerTick = micros;
        ModConfig.get().maxStacksPerTick = stacks;

        int total = 0, boxes = 0;
        for (BlockPos b : at) {
            Container c = (Container) level.getBlockEntity(b);
            for (int i = 0; i < c.getContainerSize(); i++) total += c.getItem(i).getCount();
            c.clearContent();
            level.setBlock(b, Blocks.AIR.defaultBlockState(), 2);
        }
        for (int i = 0; i < 36; i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(Items.SHULKER_BOX)) boxes += s.getCount();
            total += inside(s);
        }
        if (total != 54 * 64) fail.accept("peel into a freed slot: " + total + " stone instead of " + 54 * 64);
        if (boxes != 5) fail.accept("peel into a freed slot: " + boxes + " boxes instead of 5");
        inv.clearContent();
        oversizedBox(fail);
    }

    /** A box holding more than 27 slots (commands can make one) is never rewritten by unload: that would cut it short. */
    private static void oversizedBox(Consumer<String> fail) {
        ItemStack box = new ItemStack(Items.SHULKER_BOX);
        box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(java.util.Collections.nCopies(30, new ItemStack(Items.STONE, 64))));
        var inv = new net.minecraft.world.SimpleContainer(9);
        inv.setItem(0, box);
        var chest = new net.minecraft.world.SimpleContainer(54);
        dev.lumenmc.inventory.stash.logic.ShulkerUnloader.unload(inv, i -> true, chest, s -> true);
        int total = inside(inv.getItem(0));
        for (int i = 0; i < 54; i++) total += chest.getItem(i).getCount();
        if (total != 30 * 64) fail.accept("oversized box: " + total + " stone instead of " + 30 * 64);
    }

    private static int inside(ItemStack box) {
        return box.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItemCopyStream().mapToInt(ItemStack::getCount).sum();
    }
}
