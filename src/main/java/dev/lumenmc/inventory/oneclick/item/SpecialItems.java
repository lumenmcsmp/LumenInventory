package dev.lumenmc.inventory.oneclick.item;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.Ingredient;

import java.util.List;

/**
 * LumenMirror's Magic Mirror and Place Marker are a compass and an echo shard with custom_data, and vanilla recipes accept
 * them as such. (LumenBackpacks refuses its own items on the server, so they need nothing here.)
 */
public final class SpecialItems {
   private static final String MIRROR_KEY = "lumenmirror";

   private SpecialItems() {
   }

   public static boolean isProtected(ItemStack stack) {
      if (stack.isEmpty()) return false;
      CustomData data = stack.get(DataComponents.CUSTOM_DATA);
      return data != null && data.copyTag().contains(MIRROR_KEY);
   }

   /** @return true if one of {@code available} is a protected item the recipe would take as a plain ingredient */
   public static boolean couldBeConsumed(List<Ingredient> ingredients, Iterable<ItemStack> available) {
      for (ItemStack stack : available) {
         // vanilla never places damaged, enchanted or renamed items, so a used mirror is safe
         if (!isProtected(stack) || !Inventory.isUsableForCrafting(stack)) continue;
         for (Ingredient ingredient : ingredients) {
            if (ingredient.test(stack)) return true;
         }
      }
      return false;
   }
}
