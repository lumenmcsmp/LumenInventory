package dev.lumenmc.inventory.stash.logic;

import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;

/** Which open windows the unload button works on: placed chests (double ones too), barrels and shulker boxes only. */
public final class Unloadable {
    private Unloadable() {}

    /** The container behind the window (server side), or null for an ender chest, a backpack, a minecart or anything else. */
    public static Container of(AbstractContainerMenu menu) {
        if (!(menu instanceof ChestMenu || menu instanceof ShulkerBoxMenu) || menu.slots.isEmpty()) return null;
        Container c = menu.slots.get(0).container;
        return c instanceof ChestBlockEntity || c instanceof BarrelBlockEntity || c instanceof ShulkerBoxBlockEntity
                || c instanceof CompoundContainer ? c : null;
    }
}
