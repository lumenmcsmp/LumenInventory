package dev.lumenmc.inventory.oneclick.inventory;

import dev.lumenmc.inventory.oneclick.item.OneClickItemStack;
import java.util.function.Predicate;
import net.minecraft.world.inventory.ContainerInput;

public abstract class OneClickInventory {

   public static OneClickInventory getInstance() {
      return new OneClickInventoryImpl();
   }

   public abstract void clickSlot(int slotNum, int mouseButton, ContainerInput action);

   public void shiftClickSlot(int slotNum) {
      clickSlot(slotNum, 0, ContainerInput.QUICK_MOVE);
   }

   public void dropItem(int slotNum) {
      clickSlot(slotNum, 0, ContainerInput.THROW);
   }

   public void dropStack(int slotNum) {
      clickSlot(slotNum, 1, ContainerInput.THROW);
   }

   public abstract OneClickItemStack getSlot(int slotNum);

   public abstract int findMatchingSlot(Predicate<OneClickItemStack> predicate);
}
