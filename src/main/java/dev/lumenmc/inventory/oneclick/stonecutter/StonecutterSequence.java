package dev.lumenmc.inventory.oneclick.stonecutter;

import java.util.function.Predicate;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

/**
 * The clicks of one stonecutter craft. {@link #onResult()} is called whenever the result slot holds the wanted item: when
 * the server's update arrives, or at once when it was already there. Only ordinary slot clicks, so the server decides
 * everything. Without Shift one item is cut (the input is first reduced to one); with Shift a whole stack.
 */
public final class StonecutterSequence {
   public static final int INPUT = 0;
   public static final int RESULT = 1;

   private final StonecutterPort port;
   private final int recipe;
   private final Predicate<ItemStack> ingredient;
   private final boolean drop;
   private final boolean shift;
   private boolean prepared;

   public StonecutterSequence(StonecutterPort port, int recipe, Predicate<ItemStack> ingredient, boolean drop, boolean shift) {
      this.port = port;
      this.recipe = recipe;
      this.ingredient = ingredient;
      this.drop = drop;
      this.shift = shift;
   }

   /** @return true when done; false when it changed the input and now waits for the new result. */
   public boolean onResult() {
      if (!prepared) {
         prepared = true;
         int count = port.slot(INPUT).getCount();
         if (shift && count == 1) {
            // gather a full stack into the input first
            port.click(INPUT, 0, ContainerInput.PICKUP);
            port.click(INPUT, 0, ContainerInput.PICKUP_ALL);
            port.click(INPUT, 0, ContainerInput.PICKUP);
            port.select(recipe);
            return false;
         }
         if (!shift && !drop && count > 1) {
            port.click(INPUT, 0, ContainerInput.QUICK_MOVE);
            // no room to move the stack out: cutting now would cut all of it, so do nothing
            if (!port.slot(INPUT).isEmpty()) return true;
            refill();
            port.select(recipe);
            return false;
         }
         if (!shift && drop && count > 1) {
            port.click(RESULT, 0, ContainerInput.THROW);
            port.click(INPUT, 0, ContainerInput.QUICK_MOVE);
            refill();
            return true;
         }
      }
      if (drop) port.click(RESULT, shift ? 1 : 0, ContainerInput.THROW);
      else port.click(RESULT, 0, ContainerInput.QUICK_MOVE);
      refill();
      return true;
   }

   /** Leaves exactly one ingredient in the input for the next click. */
   private void refill() {
      if (!port.slot(INPUT).isEmpty()) return;
      int slot = port.find(ingredient);
      if (slot == -1) return;
      if (port.slot(slot).getCount() > 1) {
         port.click(slot, 0, ContainerInput.PICKUP);
         port.click(INPUT, 1, ContainerInput.PICKUP);
         port.click(slot, 0, ContainerInput.PICKUP);
      } else {
         port.click(slot, 0, ContainerInput.QUICK_MOVE);
      }
   }
}
