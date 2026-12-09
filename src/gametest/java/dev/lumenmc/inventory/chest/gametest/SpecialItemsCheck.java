package dev.lumenmc.inventory.chest.gametest;

import dev.lumenmc.inventory.chest.data.ModConfig;
import dev.lumenmc.inventory.chest.filter.ItemMatcher;
import dev.lumenmc.inventory.chest.group.GroupMode;
import dev.lumenmc.inventory.chest.job.OrganizeJob;
import dev.lumenmc.inventory.chest.job.ShulkerBin;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Backpacks never enter a shulker; mirrors and power items are their own type. Stacks are built without those mods. */
final class SpecialItemsCheck {
    private final ServerPlayer player;
    private final Consumer<String> fail;
    private Container chest;

    SpecialItemsCheck(ServerPlayer player, Consumer<String> fail) {
        this.player = player;
        this.fail = fail;
    }

    private static ItemStack marked(Item base, String key, String value) {
        ItemStack s = new ItemStack(base);
        CompoundTag t = new CompoundTag();
        t.putString(key, value);
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
        s.set(DataComponents.MAX_STACK_SIZE, 1);
        return s;
    }

    private static ItemStack boxWith(ItemStack... inside) {
        ItemStack box = new ItemStack(Items.SHULKER_BOX);
        box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(inside)));
        return box;
    }

    private static List<ItemStack> inside(ItemStack box) {
        return box.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItemCopyStream().toList();
    }

    private List<ItemStack> boxed() {
        List<ItemStack> out = new ArrayList<>();
        for (int i = 9; i < 36; i++) {
            ItemStack s = player.getInventory().getItem(i);
            if (ShulkerBin.isShulker(s)) out.addAll(inside(s));
        }
        return out;
    }

    private int inChest() {
        int n = 0;
        for (int i = 0; i < chest.getContainerSize(); i++) n += chest.getItem(i).getCount();
        return n;
    }

    private void run(GroupMode mode, boolean mix, String include, String exclude, List<ItemStack> contents, ItemStack... boxes) {
        player.getInventory().clearContent();
        for (int i = 0; i < boxes.length; i++) player.getInventory().setItem(9 + i, boxes[i]);
        chest.clearContent();
        for (int i = 0; i < contents.size(); i++) chest.setItem(i, contents.get(i).copy());
        OrganizeJob job = new OrganizeJob(player, new OrganizeJob.Options(mode, 2, mix,
                ItemMatcher.parseString(include), ItemMatcher.parseString(exclude)), p -> {});
        for (int i = 0; i < 1000 && !job.isFinished(); i++) job.tick();
        if (!job.isFinished()) fail.accept("special: job did not finish");
    }

    void run() {
        ServerLevel level = (ServerLevel) player.level();
        BlockPos center = StressSupport.groundCenter(level, 3000, 3000);
        player.setPos(center.getX() + 0.5, center.getY(), center.getZ() + 0.5);
        BlockPos at = center.offset(1, 0, 0);
        level.setBlock(at, Blocks.BARREL.defaultBlockState(), 2);
        chest = (Container) level.getBlockEntity(at);

        ItemStack bag = marked(Items.CHEST, "lumenbackpacks", "backpack");
        ItemStack holder = new ItemStack(Items.CHEST);
        holder.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(bag.copy())));
        ItemStack bundle = new ItemStack(Items.BUNDLE);
        bundle.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(List.of(ItemStackTemplate.fromNonEmptyStack(holder))));
        List<ItemStack> bags = List.of(bag, holder, bundle);
        for (GroupMode mode : GroupMode.values()) {
            run(mode, true, "", "", bags, boxWith(), boxWith(), boxWith());
            if (!boxed().isEmpty() || inChest() != 3) fail.accept("special: " + mode + " put a backpack (or its carrier) into a shulker");
        }
        ItemStack stack = new ItemStack(Items.SHULKER_BOX, 4);
        stack.set(DataComponents.MAX_STACK_SIZE, 16);
        run(GroupMode.PER_ITEM, false, "", "", bags, stack);
        if (player.getInventory().getItem(9).getCount() != 4) fail.accept("special: shulkers were peeled for a backpack");

        ItemStack[][] pairs = {
                {new ItemStack(Items.COMPASS), marked(Items.COMPASS, "lumenmirror", "magic_mirror")},
                {new ItemStack(Items.ECHO_SHARD), marked(Items.ECHO_SHARD, "lumenmirror", "place_marker")},
                {new ItemStack(Items.HEART_OF_THE_SEA), marked(Items.HEART_OF_THE_SEA, "lumenbackpacks", "power_magnet")}};
        for (ItemStack[] pair : pairs) {
            ItemStack plain = pair[0], own = pair[1];
            String id = dev.lumenmc.inventory.chest.group.Grouper.itemId(plain);
            run(GroupMode.PER_ITEM, false, "", "", List.of(plain, own), boxWith(), boxWith());
            if (inside(player.getInventory().getItem(9)).size() != 1 || inside(player.getInventory().getItem(10)).size() != 1) {
                fail.accept("special: PER_ITEM mixed " + id + " with its special version");
            }
            for (GroupMode mode : GroupMode.values()) {
                run(mode, true, "", "", List.of(own), boxWith(plain.copy()));
                if (inChest() != 1) fail.accept("special: " + mode + " put the special item into the " + id + " box");
            }
            run(GroupMode.PER_ITEM, false, id, "", List.of(own), boxWith());
            if (inChest() != 1) fail.accept("special: include " + id + " matched the special item");
            run(GroupMode.PER_ITEM, false, "", id, List.of(own), boxWith());
            if (inChest() != 1) fail.accept("special: exclude " + id + " no longer protects the special item");
            ModConfig.get().whitelist.add(id);
            run(GroupMode.PER_ITEM, false, "", "", List.of(own), boxWith());
            ModConfig.get().whitelist.remove(id);
            if (inChest() != 1) fail.accept("special: server whitelist " + id + " matched the special item");
            run(GroupMode.PER_ITEM, false, "", "", List.of(own), boxWith());
            if (inChest() != 0 || boxed().size() != 1) fail.accept("special: the special " + id + " is no longer organized at all");
        }
        chest.clearContent();
        level.removeBlock(at, false);
        player.getInventory().clearContent();
    }
}
