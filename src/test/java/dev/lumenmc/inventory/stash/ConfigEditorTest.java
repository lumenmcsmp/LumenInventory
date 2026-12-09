package dev.lumenmc.inventory.stash;

import dev.lumenmc.inventory.core.ConfigEditor;
import dev.lumenmc.inventory.stash.data.StashConfig;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ConfigEditorTest {
    @Test
    void listsEditableOptions() {
        List<String> names = ConfigEditor.options(StashConfig.class);
        assertTrue(names.containsAll(List.of("enabled", "range", "restockMode", "disabledDimensions", "blacklist")));
        assertFalse(names.contains("GSON"), "static fields are not options");
    }

    @Test
    void setsIntBooleanEnumAndList() {
        StashConfig c = new StashConfig();
        assertTrue(ConfigEditor.set(c, "range", "20").ok());
        assertEquals(20, c.range);
        assertTrue(ConfigEditor.set(c, "enabled", "FALSE").ok());
        assertFalse(c.enabled);
        assertTrue(ConfigEditor.set(c, "restockMode", "take_all").ok());
        assertEquals(StashConfig.RestockMode.TAKE_ALL, c.restockMode);
        assertTrue(ConfigEditor.set(c, "blacklist", "minecraft:elytra, minecraft:totem_of_undying").ok());
        assertEquals(List.of("minecraft:elytra", "minecraft:totem_of_undying"), c.blacklist);
        assertTrue(ConfigEditor.set(c, "blacklist", "none").ok());
        assertTrue(c.blacklist.isEmpty());
    }

    @Test
    void rejectsBadInputWithoutChangingAnything() {
        StashConfig c = new StashConfig();
        assertFalse(ConfigEditor.set(c, "range", "many").ok());
        assertFalse(ConfigEditor.set(c, "enabled", "maybe").ok());
        assertFalse(ConfigEditor.set(c, "restockMode", "everything").ok());
        assertFalse(ConfigEditor.set(c, "nope", "1").ok());
        assertEquals(32, c.range);
        assertTrue(c.enabled);
        assertEquals(StashConfig.RestockMode.FILL, c.restockMode);
    }

    @Test
    void clampFixesHandEditedValues() {
        StashConfig c = new StashConfig();
        c.maxRange = 5000;
        c.range = 900;
        c.cooldownTicks = -4;
        c.restockKeepFreeSlots = 99;
        c.restockMode = null;
        c.blacklist = null;
        c.clamp();
        assertEquals(128, c.maxRange);
        assertEquals(128, c.range);
        assertEquals(0, c.cooldownTicks);
        assertEquals(27, c.restockKeepFreeSlots);
        assertEquals(StashConfig.RestockMode.FILL, c.restockMode);
        assertNotNull(c.blacklist);
    }

    @Test
    void getReadsValues() {
        StashConfig c = new StashConfig();
        assertEquals("32", ConfigEditor.get(c, "range"));
        assertEquals("(empty)", ConfigEditor.get(c, "blacklist"));
        assertNull(ConfigEditor.get(c, "nope"));
    }
}
