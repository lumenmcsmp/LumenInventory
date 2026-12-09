package dev.lumenmc.inventory.tidyup.client;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.Gson;
import dev.lumenmc.inventory.tidyup.logic.MenuPolicy;
import dev.lumenmc.inventory.tidyup.logic.SortOrder;
import org.junit.jupiter.api.Test;

class ClientConfigTest {
    private static final String BAD = """
            {"sortOrder":"NOT_AN_ORDER","shiftSortOrder":null,"customRules":null,"startOverrideItems":["a",null],
             "buttonCorner":"MIDDLE","lockMarkColor":"red","lockMarkOpacity":900,"lockMarkRadius":-4,"packetsPerTick":0,"autoOpDelay":-5,
             "policies":{"x.Menu":{"sort":"WRONG","ignoredSlots":null},"y.Menu":null}}
            """;

    @Test
    void invalidValuesReadAsNullAndSanitizeFixesThemWithoutCrashing() {
        ClientConfig c = new Gson().fromJson(BAD, ClientConfig.class);
        assertNull(c.sortOrder); // what a typo in the file really produces, and what used to crash a key press
        assertNull(c.policies.get("x.Menu").sort);
        c.sanitize();
        assertEquals(SortOrder.CREATIVE, c.sortOrder);
        assertEquals(SortOrder.QUANTITY, c.shiftSortOrder);
        assertNotNull(c.customRules);
        assertEquals(java.util.List.of("a"), c.startOverrideItems);
        assertNotNull(c.buttonCorner);
        assertEquals("#D03030", c.lockMarkColor);
        assertEquals(100, c.lockMarkOpacity);
        assertTrue(c.lockMarkRadius >= 1 && c.lockMarkRadius <= 8);
        assertEquals(1, c.packetsPerTick);
        assertEquals(0, c.autoOpDelay);
        MenuPolicy p = c.policies.get("x.Menu");
        assertEquals(MenuPolicy.Mode.KEYBIND_BUTTON, p.sort);
        assertNotNull(p.ignoredSlots);
        assertFalse(c.policies.containsKey("y.Menu"));
    }

    @Test
    void validValuesAreKept() {
        ClientConfig c = new Gson().fromJson("{\"sortOrder\":\"ALPHABET\",\"customRules\":[\"mod:create\"],\"packetsPerTick\":12}", ClientConfig.class);
        c.sanitize();
        assertEquals(SortOrder.ALPHABET, c.sortOrder);
        assertEquals(java.util.List.of("mod:create"), c.customRules);
        assertEquals(12, c.packetsPerTick);
    }
}
