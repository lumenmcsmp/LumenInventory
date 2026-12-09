package dev.lumenmc.inventory.chest;

import dev.lumenmc.inventory.chest.filter.FilterCheck;
import dev.lumenmc.inventory.chest.net.ProgressPayload;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** "The button stays off": what may switch the panel's start button off, and for how long. */
class PanelStateTest {
    private static final long SEC = 1_000_000_000L;
    private static final Set<String> ITEMS = Set.of("minecraft:stone");

    private static ProgressPayload state(int s) {
        return new ProgressPayload(s, 0, 0, 0, 0, 0, false);
    }

    @Test
    void aFreshMovingReportMeansRunning() {
        assertTrue(ChestClient.running(state(ProgressPayload.MOVING), 100 * SEC, 101 * SEC));
        assertTrue(ChestClient.running(state(ProgressPayload.SCANNING), 100 * SEC, 101 * SEC));
    }

    @Test
    void anOldMovingReportDoesNotKeepTheButtonOffForever() {
        // the run ended without a final report (disconnect, restart): regression of "el botón sigue apagado"
        assertFalse(ChestClient.running(state(ProgressPayload.MOVING), 100 * SEC, 100 * SEC + ChestClient.STALE_NANOS));
        assertFalse(ChestClient.running(state(ProgressPayload.MOVING), 100 * SEC, 500 * SEC));
    }

    @Test
    void finishedOrNoReportMeansNotRunning() {
        for (int s : new int[] {ProgressPayload.DONE, ProgressPayload.CANCELLED, ProgressPayload.NO_SPACE}) {
            assertFalse(ChestClient.running(state(s), 100 * SEC, 100 * SEC));
        }
        assertFalse(ChestClient.running(null, 0, 100 * SEC));
    }

    @Test
    void anItemOfAnotherModNeverBlocksTheRun() {
        // a saved filter naming an item of a mod that is not installed here is ignored by the server: only a warning
        var p = FilterCheck.check("mymod:gem, minecraft:stone", ITEMS::contains);
        assertEquals(1, p.size());
        assertFalse(p.get(0).blocking());
        assertFalse(FilterCheck.anyBlocking(p));
    }

    @Test
    void typosAndBadSyntaxStillBlock() {
        assertTrue(FilterCheck.anyBlocking(FilterCheck.check("minecraft:nope", ITEMS::contains)));
        assertTrue(FilterCheck.anyBlocking(FilterCheck.check("dimond", ITEMS::contains))); // defaults to minecraft:
        assertTrue(FilterCheck.anyBlocking(FilterCheck.check("Stone", ITEMS::contains)));
        assertFalse(FilterCheck.anyBlocking(FilterCheck.check("", ITEMS::contains)));
    }
}
