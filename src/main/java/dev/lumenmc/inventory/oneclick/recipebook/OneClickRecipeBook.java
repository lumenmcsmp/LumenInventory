package dev.lumenmc.inventory.oneclick.recipebook;

import dev.lumenmc.inventory.oneclick.item.OneClickItemStack;
import dev.lumenmc.inventory.oneclick.recipebook.OneClickRecipeBookImpl;

public interface OneClickRecipeBook {
   static OneClickRecipeBook getInstance() {
      return new OneClickRecipeBookImpl();
   }

   int selectLast(boolean isShift);

   OneClickItemStack recipeResult(int recipeId);

}
