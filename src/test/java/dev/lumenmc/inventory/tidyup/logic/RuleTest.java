package dev.lumenmc.inventory.tidyup.logic;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class RuleTest {
    @Test
    void parsesKinds() {
        assertEquals(new Rule(Rule.Kind.ITEM, "minecraft:stone"), Rule.parse("item:minecraft:stone"));
        assertEquals(new Rule(Rule.Kind.TAG, "minecraft:logs"), Rule.parse("tag:#minecraft:logs"));
        assertEquals(new Rule(Rule.Kind.MOD, "create"), Rule.parse("MOD:Create"));
    }

    @Test
    void rejectsGarbage() {
        assertNull(Rule.parse(null));
        assertNull(Rule.parse("stone"));
        assertNull(Rule.parse("food:bread"));
        assertNull(Rule.parse("item:"));
        assertNull(Rule.parse(":x"));
    }

    @Test
    void roundTrips() {
        assertEquals("tag:minecraft:logs", Rule.parse("tag:#minecraft:logs").text());
    }
}
