package dev.lumenmc.inventory.oneclick.operation;

import dev.lumenmc.inventory.oneclick.client.OneClickCraftingMod;
import dev.lumenmc.inventory.oneclick.item.OneClickItemStack;
import dev.lumenmc.inventory.oneclick.stonecutter.OneClickStonecutterRecipe;
import dev.lumenmc.inventory.oneclick.stonecutter.StonecutterSequence;

public class OneClickStonecuttingOperation extends OneClickOperation {
   private final StonecutterSequence sequence;

   public OneClickStonecuttingOperation(OneClickCraftingMod mod, int selectedRecipe, OneClickStonecutterRecipe recipe, int button) {
      super(mod, selectedRecipe, button, recipe.result());
      this.sequence = new StonecutterSequence(mod.stonecutter, selectedRecipe,
            stack -> recipe.ingredient().test(new OneClickItemStack(stack)), isDrop(), isShift());
   }

   @Override
   protected boolean checkEnabled() {
      if (!getMod().config.isEnableStonecutter()) return false;
      return super.checkEnabled();
   }

   @Override
   public boolean isAwaitingRefill() {
      return sequence.awaitingRefill();
   }

   @Override
   public boolean craft() {
      return sequence.onResult();
   }
}
