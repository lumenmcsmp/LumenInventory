package dev.lumenmc.inventory.oneclick.client;

import dev.lumenmc.inventory.oneclick.event.OneClickEvents;
import dev.lumenmc.inventory.oneclick.item.OneClickItemStack;
import dev.lumenmc.inventory.oneclick.operation.OneClickStonecuttingOperation;
import dev.lumenmc.inventory.oneclick.stonecutter.OneClickStonecutterRecipe;
import dev.lumenmc.inventory.oneclick.stonecutter.StonecutterSequence;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.StonecutterScreen;

import static dev.lumenmc.inventory.oneclick.client.OneClickCraftingMod.debug;

public class OneClickStonecuttingHandler extends OneClickHandler implements OneClickEvents.StonecutterClick, OneClickEvents.ResultSlotUpdate {

   private static final int TIMEOUT_TICKS = 40;
   private int waiting;
   private boolean repeating;
   private int lastSelected = -1;
   private OneClickItemStack lastResult = OneClickItemStack.EMPTY;

   public OneClickStonecuttingHandler(OneClickCraftingMod mod) {
      super(mod);
   }

   @Override
   public void onInitialize() {
      OneClickEvents.STONECUTTER_CLICK.register(this);
      OneClickEvents.RESULT_SLOT_UPDATE.register(this);
      ScreenEvents.BEFORE_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
         if (screen instanceof StonecutterScreen) {
            ScreenEvents.afterTick(screen).register(screen2 -> {
               pending();
               tick();
            });
            ScreenKeyboardEvents.beforeKeyPress(screen)
               .register((screen2, key) -> {
                  if (hasOp()) return;
                  if (mod.input.repeatLast.guard(key.key())) return;
                  if (isRepeating) return;
                  isRepeating = true;
                  fireRepeatCraft();
               });
            ScreenEvents.remove(screen).register(screen2 -> clearOp());
         }
      });
   }

   @Override
   protected void fireRepeatCraft() {
      if (hasOp() || lastSelected < 0) return;
      // The list depends on what is in the input now: only repeat if that position still makes the same item.
      OneClickStonecutterRecipe current = mod.stonecutter.getRecipe(lastSelected);
      if (current == null || current.result().isEmpty() || !current.result().matches(lastResult)) return;
      debug("fireRepeatCraft(stonecutter): repeating recipe=" + lastSelected);
      mod.stonecutter.selectRecipe(lastSelected);
      repeating = true;
      try {
         onStonecutterClick(lastSelected, mod.config.isEnableRightClick() ? 1 : 0);
      } finally {
         repeating = false;
      }
   }

   /**
    * The result can already be there with no update on its way (the clicked recipe was already selected), and an update
    * that never comes must not leave the stonecutter deaf to clicks.
    */
   private void pending() {
      if (!hasOp()) return;
      if (op.isAwaitingRefill()) {
         if (op.craft()) onCraftComplete();
         else if (++waiting > TIMEOUT_TICKS) clearOp();
         return;
      }
      OneClickItemStack result = mod.inventory.getSlot(StonecutterSequence.RESULT);
      if (result != null && !result.isEmpty() && op.checkOutput(result)) advance();
      else if (++waiting > TIMEOUT_TICKS) clearOp();
   }

   private void advance() {
      waiting = 0;
      if (op.craft()) {
         debug("stonecutter: craft complete");
         onCraftComplete();
      }
   }

   @Override
   public void onResultSlotUpdate(OneClickItemStack stack) {
      if (!hasOp()) {
         debug("onResultSlotUpdate(stonecutter): no active operation, ignoring " + stack.count() + " " + stack.stack()
            .getItemName().getString(), () -> {
            Screen screen = Minecraft.getInstance().gui.screen();
            return screen instanceof StonecutterScreen;
         });
         return;
      }
      if (op.isAwaitingRefill()) return; // the tick handles it
      if (!op.checkOutput(stack)) {
         debug(
            "onResultSlotUpdate(stonecutter): output mismatch (expected=" + op.getResult() + " got=" + stack + "), ignoring");
         return;
      }
      debug("onResultSlotUpdate(stonecutter): output matched " + stack);
      advance();
   }

   @Override
   public void onStonecutterClick(int selectedRecipe, int button) {
      if (hasOp() && op.isAwaitingRefill()) clearOp(); // a new click does not wait for the old refill
      if (hasOp()) {
         debug("onStonecutterClick: operation in progress, ignoring re-entrant selectRecipe call");
         return;
      }
      debug("onStonecutterClick: recipe=" + selectedRecipe + " button=" + button);
      OneClickStonecutterRecipe recipe = mod.stonecutter.getRecipe(selectedRecipe);
      if (recipe == null) return;
      setOp(new OneClickStonecuttingOperation(mod, selectedRecipe, recipe, button));
      if (op.notValid()) {
         debug("onStonecutterClick: operation invalid, discarding");
         clearOp();
         return;
      }
      debug("onStonecutterClick: operation valid, waiting for result slot update");
      lastSelected = selectedRecipe;
      lastResult = recipe.result();
      startHold(button);
      waiting = 0;
      OneClickItemStack result = mod.inventory.getSlot(StonecutterSequence.RESULT);
      // already selected before this click: the result is there and the server sends nothing (repeats wait for a tick)
      if (result != null && !result.isEmpty() && op.checkOutput(result) && !repeating) advance();
   }
}
