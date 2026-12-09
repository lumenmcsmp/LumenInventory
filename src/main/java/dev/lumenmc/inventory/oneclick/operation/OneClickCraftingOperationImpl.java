package dev.lumenmc.inventory.oneclick.operation;

import dev.lumenmc.inventory.oneclick.client.OneClickCraftingMod;
import dev.lumenmc.inventory.oneclick.item.OneClickItemStack;
import dev.lumenmc.inventory.oneclick.item.SpecialItems;
import dev.lumenmc.inventory.mixin.oneclick.ClientRecipeBookAccessor;
import dev.lumenmc.inventory.oneclick.operation.OneClickCraftingOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.StackedItemContents;
import net.minecraft.world.inventory.RecipeBookMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.display.RecipeDisplayEntry;
import net.minecraft.world.item.crafting.display.RecipeDisplayId;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static dev.lumenmc.inventory.oneclick.client.OneClickCraftingMod.debug;

public class OneClickCraftingOperationImpl extends OneClickCraftingOperation {
   public OneClickCraftingOperationImpl(OneClickCraftingMod mod, int recipeId, int button) {
      super(mod, recipeId, button, mod.recipeBook.recipeResult(recipeId));
   }

   /** Never take the result by itself when a Magic Mirror or Place Marker could be the compass or shard used up. */
   @Override
   protected boolean checkEnabled() {
      if (!super.checkEnabled()) return false;
      LocalPlayer player = Minecraft.getInstance().player;
      if (player == null) return false;
      RecipeDisplayEntry entry = ((ClientRecipeBookAccessor) player.getRecipeBook()).getKnown()
         .get(new RecipeDisplayId(getRecipeId()));
      if (entry == null || entry.craftingRequirements().isEmpty()) return true;
      List<ItemStack> available = new ArrayList<>();
      for (Slot slot : player.containerMenu.slots) available.add(slot.getItem());
      if (!SpecialItems.couldBeConsumed(entry.craftingRequirements().get(), available)) return true;
      player.sendOverlayMessage(Component.translatable("message.lumenoneclickcrafting.protected_item"));
      return false;
   }

   @Override
   public boolean anySlotMax() {
      Minecraft minecraft = Minecraft.getInstance();
      if (!(minecraft.gui.screen() instanceof AbstractRecipeBookScreen<? extends RecipeBookMenu> screen)) {
         return false;
      }
      int maxGridSlot = screen instanceof InventoryScreen ? 4 : 9;

      for (int slotIdx = 1; slotIdx <= maxGridSlot; slotIdx++) {
         OneClickItemStack s = getMod().inventory.getSlot(slotIdx);
         if (!s.isEmpty() && s.count() >= s.stack().getMaxStackSize()) {
            return true;
         }
      }
      return false;
   }

   @Override
   public boolean canCraftMore() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (player == null) return false;
      Map<RecipeDisplayId, RecipeDisplayEntry> recipes = ((ClientRecipeBookAccessor) player.getRecipeBook()).getKnown();
      RecipeDisplayEntry entry = recipes.get(new RecipeDisplayId(getRecipeId()));
      StackedItemContents contents = new StackedItemContents();
      player.getInventory().fillStackedContents(contents);
      // ingredients the server can bring from shulkers count too: then it will change the grid and we wait for it
      dev.lumenmc.inventory.craft.client.CraftClient.account(player.containerMenu.containerId, contents);
      return !entry.canCraft(contents);
   }

   @Override
   public boolean craft() {
      Minecraft minecraft = Minecraft.getInstance();
      if (!(minecraft.gui.screen() instanceof AbstractRecipeBookScreen<? extends RecipeBookMenu>)) {
         return false;
      }
      if (isDrop()) {
         if (isShift()) {
            debug("craft: drop stack (slot 0)");
            getMod().inventory.dropStack(0);
         } else {
            debug("craft: drop item (slot 0)");
            getMod().inventory.dropItem(0);
         }
      } else {
         debug("craft: shift-click (slot 0)");
         getMod().inventory.shiftClickSlot(0);
      }
      return true;
   }
}
