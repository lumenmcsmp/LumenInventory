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
   private boolean awaiting;
   /** What was in the input when the craft started: only the same item with the same components goes back in. */
   private ItemStack template = ItemStack.EMPTY;

   public StonecutterSequence(StonecutterPort port, int recipe, Predicate<ItemStack> ingredient, boolean drop, boolean shift) {
      this.port = port;
      this.recipe = recipe;
      this.ingredient = ingredient;
      this.drop = drop;
      this.shift = shift;
   }

   /** The result was taken and the input has not emptied yet: call {@link #onResult()} again every tick. */
   public boolean awaitingRefill() {
      return awaiting;
   }

   /** @return true when done; false when it waits for the new result or for the input to empty. */
   public boolean onResult() {
      if (awaiting) return restock();
      if (!prepared) {
         prepared = true;
         template = port.slot(INPUT).copy();
         int count = template.getCount();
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
            putOne();
            port.select(recipe);
            return false;
         }
         if (!shift && drop && count > 1) {
            port.click(RESULT, 0, ContainerInput.THROW);
            port.click(INPUT, 0, ContainerInput.QUICK_MOVE);
            return await();
         }
      }
      if (drop) port.click(RESULT, shift ? 1 : 0, ContainerInput.THROW);
      else port.click(RESULT, 0, ContainerInput.QUICK_MOVE);
      return await();
   }

   private boolean await() {
      awaiting = true;
      return restock();
   }

   private int findSame() {
      return port.find(s -> !s.isEmpty() && ItemStack.isSameItemSameComponents(s, template) && ingredient.test(s));
   }

   /**
    * The client only predicts one cut of a shift take; the server's update empties the input later. Until then wait (the
    * caller gives up after a timeout). Once empty, move a full stack in and select the recipe again.
    */
   private boolean restock() {
      if (!port.slot(INPUT).isEmpty()) return false;
      boolean moved = false;
      // bounded: every pass empties its source slot or fills the input
      for (int pass = 0; pass < 36; pass++) {
         ItemStack in = port.slot(INPUT);
         if (!in.isEmpty() && in.getCount() >= in.getMaxStackSize()) break;
         int slot = findSame();
         if (slot == -1) break;
         port.click(slot, 0, ContainerInput.PICKUP);
         port.click(INPUT, 0, ContainerInput.PICKUP);
         port.click(slot, 0, ContainerInput.PICKUP); // what did not fit goes back
         moved = true;
         if (port.slot(INPUT).isEmpty()) break; // the click was refused
      }
      if (moved) port.select(recipe);
      return true;
   }

   /** Exactly one ingredient into the emptied input, so a plain click cuts one. */
   private void putOne() {
      int slot = findSame();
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
