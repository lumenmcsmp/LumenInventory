package dev.lumenmc.inventory.gametest;

import dev.lumenmc.backpacks.BackpackData;
import dev.lumenmc.backpacks.BackpackLayout;
import dev.lumenmc.backpacks.ModItems;
import dev.lumenmc.backpacks.WornBackpack;
import dev.lumenmc.backpacks.api.Upgrade;
import dev.lumenmc.backpacks.power.AutoSwitch;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** Real LumenBackpacks AutoSwitch loans for the tests: a worn backpack lends its pickaxe to the hand. */
public final class Loan {
    private Loan() {}

    /** Wears a backpack with the AutoSwitch upgrade and a pickaxe in the first tool slot; {@code storage} goes in slot 0. */
    public static ItemStack wear(ServerPlayer p, ItemStack storage) {
        ItemStack bag = ModItems.backpack();
        List<ItemStack> in = BackpackData.read(bag);
        in.set(0, storage);
        in.set(BackpackLayout.TOOL_SLOT, new ItemStack(Items.IRON_PICKAXE));
        BackpackData.write(bag, in);
        dev.lumenmc.backpacks.power.Powers.setOn(bag, Upgrade.AUTOSWITCH.id(), true); // 0.14: the power is a switch, no gem
        WornBackpack.set(p, bag);
        return bag;
    }

    /** Starts mining stone, so the pickaxe comes to the selected slot (0) and what was there waits in the tool slot. */
    public static boolean borrow(ServerPlayer p) {
        p.containerMenu = p.inventoryMenu;
        p.getInventory().setSelectedSlot(0);
        BlockPos at = p.blockPosition().offset(1, 1, 0);
        p.level().setBlock(at, Blocks.STONE.defaultBlockState(), 2);
        AutoSwitch.onMine(p, at);
        p.level().setBlock(at, Blocks.AIR.defaultBlockState(), 2);
        return p.getMainHandItem().is(Items.IRON_PICKAXE) && !BackpackData.swap(WornBackpack.get(p)).isEmpty();
    }

    /** The pickaxe is back in its tool slot and no exchange is pending. */
    public static boolean returned(ItemStack bag) {
        return BackpackData.swap(bag).isEmpty() && BackpackData.read(bag).get(BackpackLayout.TOOL_SLOT).is(Items.IRON_PICKAXE);
    }

    public static void end(ServerPlayer p) {
        AutoSwitch.finish(p);
        WornBackpack.set(p, ItemStack.EMPTY);
        p.getInventory().clearContent();
    }
}
