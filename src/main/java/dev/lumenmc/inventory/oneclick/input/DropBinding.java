package dev.lumenmc.inventory.oneclick.input;

import dev.lumenmc.inventory.mixin.oneclick.KeyMappingAccessor;
import net.minecraft.client.Minecraft;

public class DropBinding extends InputBindingImpl {
   public DropBinding() {
      super(null);
   }

   @Override
   public boolean isDown() {
      return OneClickCraftingInput.isKeyDown(
         OneClickCraftingInput.keyboardCode(((KeyMappingAccessor) Minecraft.getInstance().options.keyDrop).getKey()));
   }
}
