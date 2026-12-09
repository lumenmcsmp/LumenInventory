package dev.lumenmc.inventory.oneclick.operation;

import dev.lumenmc.inventory.oneclick.client.OneClickCraftingMod;
import static dev.lumenmc.inventory.oneclick.client.OneClickCraftingMod.debug;
import dev.lumenmc.inventory.oneclick.item.OneClickItemStack;


public abstract class OneClickOperation {
   private final OneClickCraftingMod mod;
   private final int recipeId;
   private final int button;
   private final boolean isDrop;
   private final boolean isShift;
   private final OneClickItemStack result;
   private final boolean isValid;

   public OneClickOperation(OneClickCraftingMod mod, int recipeId, int button, OneClickItemStack result) {
      this.mod = mod;
      this.recipeId = recipeId;
      this.button = button;
      this.result = result;
      this.isDrop = mod.config.isDropEnable() && mod.input.drop.isDown();
      this.isShift = mod.input.isShiftDown();
      this.isValid = checkEnabled();
      debug("Operation created: type=" + getClass().getSimpleName() + " recipeId=" + recipeId
            + " button=" + button + " result=" + result + " drop=" + isDrop + " shift=" + isShift
            + " valid=" + isValid);
   }

   protected boolean checkEnabled() {
      if (!mod.config.isEnabled() || result.isEmpty()) return false;
      if (button == 0 && !mod.config.isEnableLeftClick()) {
         return false;
      } else if (button == 1 && !mod.config.isEnableRightClick()) {
         return false;
      } else if (button == -1) {
         return false;
      }
      boolean alwaysOn = mod.config.isAlwaysOn();
      if (mod.config.isCtrlHold() && mod.input.isControlDown()) return !alwaysOn;
      if (mod.config.isAltHold() && mod.input.isAltDown()) return !alwaysOn;
      if (mod.input.toggleHold.isDown()) return !alwaysOn;
      return alwaysOn;
   }

   public boolean checkOutput(OneClickItemStack output) {
      return result.matches(output);
   }

   public boolean shouldWaitForResultSlotUpdate() {
      return true;
   }

   public boolean notValid() {
      return !isValid;
   }

   public OneClickCraftingMod getMod() {
      return mod;
   }

   public int getRecipeId() {
      return recipeId;
   }

   public int getButton() {
      return button;
   }

   public boolean isDrop() {
      return isDrop;
   }

   public boolean isShift() {
      return isShift;
   }

   public OneClickItemStack getResult() {
      return result;
   }

   public abstract boolean craft();

   /** Waiting for something after the craft itself (the stonecutter's input to empty). */
   public boolean isAwaitingRefill() {
      return false;
   }
}
