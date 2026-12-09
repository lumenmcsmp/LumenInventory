package dev.lumenmc.inventory.mixin.oneclick;

import dev.lumenmc.inventory.oneclick.config.OneClickCraftingConfig;
import net.minecraft.client.gui.components.AbstractWidget;
import dev.lumenmc.inventory.oneclick.input.MouseButtons;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(targets = "net.minecraft.client.gui.screens.recipebook.OverlayRecipeComponent$OverlayRecipeButton")
public abstract class OverlayRecipeButtonMixin extends AbstractWidget {
   public OverlayRecipeButtonMixin(int x, int y, int width, int height, Component message) {
      super(x, y, width, height, message);
   }

   @Override
   public boolean isValidClickButton(MouseButtonInfo buttonInfo) {
      if (buttonInfo.button() == MouseButtons.RIGHT && OneClickCraftingConfig.getInstance().rightClickActive()) {
         return true;
      }
      return super.isValidClickButton(buttonInfo);
   }
}
