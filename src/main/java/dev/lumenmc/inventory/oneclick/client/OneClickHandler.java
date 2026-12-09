package dev.lumenmc.inventory.oneclick.client;

import dev.lumenmc.inventory.oneclick.operation.OneClickOperation;

import static dev.lumenmc.inventory.oneclick.client.OneClickCraftingMod.debug;

public abstract class OneClickHandler {
   protected OneClickCraftingMod mod;
   protected boolean isRepeating;
   protected int repeatDelayInitial;
   protected int repeatDelayInterval;
   protected OneClickOperation op;
   /** Mouse button (0 left, 1 right) whose hold keeps repeating the last craft, or -1. */
   protected int holdButton = -1;

   public OneClickHandler(OneClickCraftingMod mod) {
      this.mod = mod;
      this.isRepeating = false;
      this.repeatDelayInitial = -1;
      this.repeatDelayInterval = -1;
      this.op = null;
   }

   public abstract void onInitialize();

   /** A recipe was clicked: if hold-to-repeat is on, keep repeating while the button stays down. */
   protected final void startHold(int button) {
      if (!mod.config.holdRepeatActive()) return;
      // A repeated craft reports a fixed button: keep following the one that is physically held.
      if (!isHoldDown()) holdButton = button;
      isRepeating = true;
   }

   private boolean isHoldDown() {
      if (holdButton < 0) return false;
      net.minecraft.client.MouseHandler mouse = net.minecraft.client.Minecraft.getInstance().mouseHandler;
      return holdButton == 0 ? mouse.isLeftPressed() : mouse.isRightPressed();
   }

   public final void tick() {
      if (!mod.input.repeatLast.isDown() && !isHoldDown()) {
         holdButton = -1;
         isRepeating = false;
         repeatDelayInitial = -1;
         repeatDelayInterval = -1;
         return;
      }
      if (repeatDelayInitial > 0) {
         repeatDelayInitial--;
         if (repeatDelayInitial == 0) {
            fireRepeatCraft();
         }
      } else if (repeatDelayInterval > 0) {
         repeatDelayInterval--;
      } else if (repeatDelayInterval == 0) {
         repeatDelayInterval = -1;
         fireRepeatCraft();
      }
   }

   /**
    * Called immediately after a craft cycle completes. If the repeat key is held and the
    * initial delay has elapsed, fires the next craft without waiting for the next tick.
    * Otherwise, resets state so {@link #tick()} can fire it once the delay elapses.
    */
   protected void onCraftComplete() {
      debug("onCraftComplete: clearing op, isRepeating=" + isRepeating);
      debug("onCraftComplete: repeatDelayInitial = " + repeatDelayInitial);
      debug("onCraftComplete: repeatDelayInterval = " + repeatDelayInterval);
      clearOp();
      if (!isRepeating) return;
      if (repeatDelayInitial == -1) {
         repeatDelayInitial = mod.config.getRepeatDelay();
         debug("onCraftComplete: set repeatDelayInitial = " + repeatDelayInitial);
      }
      if (repeatDelayInterval == -1) {
         repeatDelayInterval = mod.config.getRepeatInterval();
         debug("onCraftComplete: set repeatDelayInterval = " + repeatDelayInterval);
      }
      if (repeatDelayInitial == 0 && repeatDelayInterval == 0) {
         repeatDelayInterval = -1;
         fireRepeatCraft();
      }
   }

   /**
    * Fires one repeat craft using the last-selected recipe. Implemented by each handler.
    */
   protected abstract void fireRepeatCraft();

   protected boolean hasOp() {
      return this.op != null;
   }

   protected OneClickOperation getOp() {
      return this.op;
   }

   protected void clearOp() {
      this.op = null;
   }

   protected void setOp(OneClickOperation op) {
      this.op = op;
   }
}
