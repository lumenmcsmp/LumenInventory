package dev.lumenmc.inventory.oneclick;

import dev.lumenmc.inventory.oneclick.client.FreezeController;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FreezeControllerTest {
   private static final long TIMEOUT = 1000;

   @Test
   void notFrozenWithoutClick() {
      FreezeController f = new FreezeController();
      assertFalse(f.shouldDefer(0, true, TIMEOUT));
   }

   @Test
   void defersWhileMouseInsideAndWithinTimeout() {
      FreezeController f = new FreezeController();
      f.onClick(0);
      assertTrue(f.shouldDefer(500, true, TIMEOUT));
      assertTrue(f.shouldDefer(999, true, TIMEOUT));
   }

   @Test
   void timeoutEndsFreeze() {
      FreezeController f = new FreezeController();
      f.onClick(0);
      assertFalse(f.shouldDefer(1000, true, TIMEOUT));
      assertFalse(f.isActive());
   }

   @Test
   void mouseLeavingEndsFreeze() {
      FreezeController f = new FreezeController();
      f.onClick(0);
      assertFalse(f.shouldDefer(10, false, TIMEOUT));
      assertFalse(f.isActive());
   }

   @Test
   void newClickExtendsFreeze() {
      FreezeController f = new FreezeController();
      f.onClick(0);
      f.onClick(900);
      assertTrue(f.shouldDefer(1800, true, TIMEOUT));
      assertFalse(f.shouldDefer(1900, true, TIMEOUT));
   }

   @Test
   void pendingRefreshReplaysExactlyOnceAfterFreeze() {
      FreezeController f = new FreezeController();
      f.onClick(0);
      assertTrue(f.shouldDefer(100, true, TIMEOUT));
      f.markPending();
      assertFalse(f.consumePending(200, true, TIMEOUT));
      assertTrue(f.consumePending(1200, true, TIMEOUT));
      assertFalse(f.consumePending(1300, true, TIMEOUT));
   }

   @Test
   void noPendingMeansNoReplay() {
      FreezeController f = new FreezeController();
      f.onClick(0);
      assertFalse(f.consumePending(5000, false, TIMEOUT));
   }

   @Test
   void resetClearsEverything() {
      FreezeController f = new FreezeController();
      f.onClick(0);
      f.markPending();
      f.reset();
      assertFalse(f.shouldDefer(1, true, TIMEOUT));
      assertFalse(f.consumePending(2, true, TIMEOUT));
   }
}
