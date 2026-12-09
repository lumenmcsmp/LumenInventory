package dev.lumenmc.inventory.oneclick.client;

/**
 * Decides when the recipe book should keep its layout frozen.
 * <p>
 * Every craft changes the inventory, which makes vanilla re-filter the book ("craftable only")
 * and shift recipes under the cursor. A click starts a freeze; it ends when the mouse leaves the
 * book or when {@code timeoutMs} pass without another click. Refreshes that arrive in between are
 * remembered ({@link #markPending()}) so exactly one can run after the freeze ends.
 * <p>
 * Pure logic: no Minecraft types, time is passed in, so it is unit tested.
 */
public final class FreezeController {
   private boolean active;
   private boolean pending;
   private long lastClickMs;

   /** A recipe was clicked: start or extend the freeze. */
   public void onClick(long nowMs) {
      active = true;
      lastClickMs = nowMs;
   }

   /**
    * @return true if refreshes must be held back right now. Ends the freeze (returns false)
    * when the mouse is outside the book or the timeout elapsed since the last click.
    */
   public boolean shouldDefer(long nowMs, boolean mouseInBook, long timeoutMs) {
      if (!active) return false;
      if (!mouseInBook || nowMs - lastClickMs >= timeoutMs) {
         active = false;
         return false;
      }
      return true;
   }

   /** A refresh was held back; remember it. */
   public void markPending() {
      pending = true;
   }

   /** @return true once if a held-back refresh is waiting and the freeze is over. */
   public boolean consumePending(long nowMs, boolean mouseInBook, long timeoutMs) {
      if (!pending || shouldDefer(nowMs, mouseInBook, timeoutMs)) return false;
      pending = false;
      return true;
   }

   public boolean isActive() {
      return active;
   }

   public void reset() {
      active = false;
      pending = false;
   }
}
