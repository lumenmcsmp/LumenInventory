package dev.lumenmc.inventory.tracker.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class HighlightTest {
    @Test
    void oldDefaultBecomesFifteenSecondsOnlyOnce() {
        ClientConfig old = new ClientConfig();
        old.highlightSeconds = 120;
        assertTrue(old.migrate());
        assertEquals(15, old.highlightSeconds);
        old.highlightSeconds = 120; // chosen again on purpose
        assertFalse(old.migrate());
        assertEquals(120, old.highlightSeconds);

        ClientConfig chosen = new ClientConfig();
        chosen.highlightSeconds = 60;
        chosen.migrate();
        assertEquals(60, chosen.highlightSeconds);
    }

    @Test
    void blinksSlowly() {
        assertTrue(Highlights.lit(0));
        assertFalse(Highlights.lit(Highlights.BLINK_ON_MS));
        assertTrue(Highlights.lit(Highlights.BLINK_PERIOD_MS));
        assertTrue(Highlights.BLINK_PERIOD_MS >= 1000);
    }
}
