package dev.lumenmc.inventory.oneclick.stonecutter;

import dev.lumenmc.inventory.oneclick.client.OneClickCraftingMod;
import java.util.function.Predicate;
import net.minecraft.world.inventory.ContainerInput;
import dev.lumenmc.inventory.oneclick.item.OneClickItemStack;
import dev.lumenmc.inventory.oneclick.stonecutter.OneClickStonecutter;
import dev.lumenmc.inventory.oneclick.stonecutter.OneClickStonecutterRecipe;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.StonecutterScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.SelectableRecipe;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;

import static dev.lumenmc.inventory.oneclick.client.OneClickCraftingMod.debug;

public class OneClickStonecutterImpl implements OneClickStonecutter {

   @Override
   public ItemStack slot(int menuSlot) {
      OneClickItemStack s = OneClickCraftingMod.getInstance().inventory.getSlot(menuSlot);
      return s == null ? ItemStack.EMPTY : s.stack();
   }

   @Override
   public void click(int menuSlot, int button, ContainerInput input) {
      OneClickCraftingMod.getInstance().inventory.clickSlot(menuSlot, button, input);
   }

   @Override
   public int find(Predicate<ItemStack> ingredient) {
      return OneClickCraftingMod.getInstance().inventory.findMatchingSlot(s -> ingredient.test(s.stack()));
   }

   @Override
   public void selectRecipe(int recipeId) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (player == null) return;
      if (minecraft.gameMode == null) return;
      if (!(minecraft.gui.screen() instanceof StonecutterScreen stonecutterScreen)) return;
      StonecutterMenu menu = stonecutterScreen.getMenu();
      menu.clickMenuButton(minecraft.player, recipeId);
      minecraft.gameMode.handleInventoryButtonClick(menu.containerId, recipeId);
   }

   @Override
   public OneClickStonecutterRecipe getRecipe(int recipeId) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (player == null) return null;
      if (minecraft.level == null) return null;
      if (!(minecraft.gui.screen() instanceof StonecutterScreen stonecutterScreen)) return null;
      StonecutterMenu menu = stonecutterScreen.getMenu();
      if (recipeId < 0 || recipeId >= menu.getNumberOfVisibleRecipes()) {
         debug("onStonecutterClick: no recipe at that position, ignoring");
         return OneClickStonecutterRecipe.EMPTY;
      }
      SelectableRecipe.SingleInputEntry<StonecutterRecipe> entry = menu.getVisibleRecipes()
         .entries().get(recipeId);
      ContextMap context = SlotDisplayContext.fromLevel(minecraft.level);
      SelectableRecipe<StonecutterRecipe> selectableRecipe = entry.recipe();
      ItemStack result = selectableRecipe.optionDisplay().resolveForFirstStack(context);
      if (result.isEmpty()) return OneClickStonecutterRecipe.EMPTY;
      // Use recipe.input() if available, otherwise fall back to the entry's ingredient (client-side display recipes).
      if (selectableRecipe.recipe().isPresent()) {
         StonecutterRecipe recipe = selectableRecipe.recipe().get().value();
         return new OneClickStonecutterRecipe(new OneClickItemStack(result), ingredient -> recipe.input().test(ingredient.stack()));
      }
      return new OneClickStonecutterRecipe(new OneClickItemStack(result), ingredient -> entry.input().test(ingredient.stack()));
   }

}
