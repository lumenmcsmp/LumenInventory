package dev.lumenmc.inventory.oneclick.stonecutter;

import java.util.function.Predicate;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

/** What {@link StonecutterSequence} may do to the open stonecutter: slot clicks and recipe selection, nothing else. */
public interface StonecutterPort {
   ItemStack slot(int menuSlot);

   void click(int menuSlot, int button, ContainerInput input);

   void select(int recipe);

   /** An unlocked player inventory menu slot holding a matching stack, or -1. */
   int find(Predicate<ItemStack> ingredient);
}
