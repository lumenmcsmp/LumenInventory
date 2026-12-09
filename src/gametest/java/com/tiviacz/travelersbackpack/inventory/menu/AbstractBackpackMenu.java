package com.tiviacz.travelersbackpack.inventory.menu;

import com.tiviacz.travelersbackpack.inventory.BackpackWrapper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;

/** TEST DOUBLE (same FQCN as the real class, only exists in the gametest source set). */
public abstract class AbstractBackpackMenu extends AbstractContainerMenu {
    protected final BackpackWrapper wrapper;

    protected AbstractBackpackMenu(MenuType<?> type, int id, BackpackWrapper wrapper) {
        super(type, id);
        this.wrapper = wrapper;
    }

    public BackpackWrapper getWrapper() { return wrapper; }

    @Override
    public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }

    @Override
    public boolean stillValid(Player player) { return true; }
}
