package dev.lumenmc.inventory.mixin.oneclick;

import dev.lumenmc.inventory.oneclick.config.OneClickCraftingConfig;
import dev.lumenmc.inventory.oneclick.event.OneClickEvents;
import dev.lumenmc.inventory.oneclick.input.MouseButtons;
import net.minecraft.client.gui.screens.inventory.StonecutterScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.StonecutterMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(StonecutterScreen.class)
public class StonecutterScreenMixin {

   /**
    * Vanilla ignores a click on the recipe that is already selected ({@code clickMenuButton} answers false), so nothing
    * could be crafted with it again. With one click crafting on, that click counts too (the server ignores the packet).
    */
   @Redirect(method = "mouseClicked(Lnet/minecraft/client/input/MouseButtonEvent;Z)Z",
         at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/StonecutterMenu;clickMenuButton(Lnet/minecraft/world/entity/player/Player;I)Z"))
   private boolean lumeninventory$selectedAgain(StonecutterMenu menu, Player player, int index) {
      if (menu.clickMenuButton(player, index)) return true;
      OneClickCraftingConfig config = OneClickCraftingConfig.getInstance();
      return config.isEnabled() && config.isEnableStonecutter() && menu.getSelectedRecipeIndex() == index;
   }

   // Ordinal 0: a recipe button was clicked (vanilla has just sent the button packet).
   @Inject(at = @At(value = "RETURN", ordinal = 0), method = "mouseClicked(Lnet/minecraft/client/input/MouseButtonEvent;Z)Z")
   private void lumeninventory$recipeClicked(MouseButtonEvent click, boolean doubled, CallbackInfoReturnable<Boolean> cir) {
      StonecutterScreen screen = (StonecutterScreen) (Object) this;
      int selectedRecipe = screen.getMenu().getSelectedRecipeIndex();
      if (selectedRecipe != -1) {
         OneClickEvents.STONECUTTER_CLICK.invoker().onStonecutterClick(selectedRecipe, MouseButtons.toInternal(click.button()));
      }
   }
}
