package dev.lumenmc.inventory.mixin.oneclick;

import dev.lumenmc.inventory.oneclick.event.OneClickEvents;
import dev.lumenmc.inventory.oneclick.item.OneClickItemStack;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The server filled a result slot: only the client ever calls this three argument {@code setItem}. */
@Mixin(AbstractContainerMenu.class)
public class ResultSlotMixin {
   @Inject(at = @At("TAIL"), method = "setItem(IILnet/minecraft/world/item/ItemStack;)V")
   private void lumeninventory$result(int slot, int stateId, ItemStack itemStack, CallbackInfo ci) {
      if (itemStack.isEmpty()) return;
      Object menu = this;
      if (menu instanceof CraftingMenu && slot == CraftingMenu.RESULT_SLOT
            || menu instanceof InventoryMenu && slot == InventoryMenu.RESULT_SLOT
            || menu instanceof StonecutterMenu && slot == StonecutterMenu.RESULT_SLOT) {
         OneClickEvents.RESULT_SLOT_UPDATE.invoker().onResultSlotUpdate(new OneClickItemStack(itemStack));
      }
   }
}
