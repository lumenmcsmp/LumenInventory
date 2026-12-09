package dev.lumenmc.inventory.mixin.oneclick;

import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.gui.screens.recipebook.RecipeCollection;
import net.minecraft.world.item.crafting.display.RecipeDisplayId;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(RecipeBookComponent.class)
public interface RecipeBookComponentAccessor {
   @Accessor
   RecipeDisplayId getLastRecipe();

   @Accessor
   RecipeCollection getLastRecipeCollection();

   @Invoker
   int callGetXOrigin();

   @Invoker
   int callGetYOrigin();

   @Invoker
   boolean callTryPlaceRecipe(RecipeCollection collection, RecipeDisplayId recipeDisplayId, boolean shift);
}
