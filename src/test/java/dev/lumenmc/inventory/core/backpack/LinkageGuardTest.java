package dev.lumenmc.inventory.core.backpack;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class LinkageGuardTest {
    @Test
    void aMissingMethodOfTheOtherModBecomesTheFallback() {
        AtomicInteger failures = new AtomicInteger();
        String r = LinkageGuard.call(() -> { throw new NoSuchMethodError("totalStorageSlots"); }, "fallback", e -> failures.incrementAndGet());
        assertEquals("fallback", r);
        assertEquals(1, failures.get());
        assertEquals("x", LinkageGuard.call(() -> { throw new NoClassDefFoundError("dev/lumenmc/backpacks/BackpackMenu"); }, "x", e -> {}));
    }

    @Test
    void normalResultsAndOrdinaryBugsPassThrough() {
        assertEquals(5, LinkageGuard.call(() -> 5, 0, e -> fail()));
        assertThrows(IllegalStateException.class, () -> LinkageGuard.call(() -> { throw new IllegalStateException(); }, 0, e -> fail()));
    }
}
