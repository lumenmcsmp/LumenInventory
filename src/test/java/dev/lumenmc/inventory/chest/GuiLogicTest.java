package dev.lumenmc.inventory.chest;

import dev.lumenmc.inventory.chest.filter.FilterCheck;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class GuiLogicTest {
    private static final Set<String> ITEMS = Set.of("minecraft:stone", "minecraft:diamond", "mymod:gem");

    @Test
    void validEntriesPass() {
        assertTrue(FilterCheck.check("minecraft:stone, diamond, mymod:gem, #minecraft:logs", ITEMS::contains).isEmpty());
        assertTrue(FilterCheck.check("", ITEMS::contains).isEmpty());
        assertTrue(FilterCheck.check(null, ITEMS::contains).isEmpty());
    }

    @Test
    void unknownItemIsReportedButTagsAreNot() {
        List<FilterCheck.Problem> p = FilterCheck.check("minecraft:stone, minecraft:nope, #any:tag", ITEMS::contains);
        assertEquals(1, p.size());
        assertEquals("minecraft:nope", p.get(0).entry());
        assertEquals("unknown", p.get(0).reason());
    }

    @Test
    void badSyntaxIsReported() {
        List<FilterCheck.Problem> p = FilterCheck.check("Stone, minecraft:stone, b:c:d", ITEMS::contains);
        assertEquals("Stone", p.get(0).entry());
        assertEquals("syntax", p.get(0).reason());
        assertEquals("b:c:d", p.get(1).entry());
        assertEquals("syntax", p.get(1).reason());
    }

    @Test
    void tooManyEntriesStopsAtTheLimit() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i <= FilterCheck.MAX_ENTRIES; i++) sb.append("minecraft:stone,");
        List<FilterCheck.Problem> p = FilterCheck.check(sb.toString(), ITEMS::contains);
        assertEquals(1, p.size());
        assertEquals("too_many", p.get(0).reason());
    }
}
