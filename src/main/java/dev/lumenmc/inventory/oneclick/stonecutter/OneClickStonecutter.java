package dev.lumenmc.inventory.oneclick.stonecutter;

public interface OneClickStonecutter extends StonecutterPort {
   static OneClickStonecutter getInstance() {
      return new OneClickStonecutterImpl();
   }

   void selectRecipe(int recipeId);

   @Override
   default void select(int recipe) {
      selectRecipe(recipe);
   }

   OneClickStonecutterRecipe getRecipe(int recipeId);
}
