package dev.lumenmc.inventory.chest;

import dev.lumenmc.inventory.core.ConfigEditor;
import dev.lumenmc.inventory.chest.data.ModConfig;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ConfigEditorTest {
    @Test
    void listsEditableOptionsButNotCategories() {
        List<String> names = ConfigEditor.options(ModConfig.class);
        assertTrue(names.containsAll(List.of("enabled", "maxRadius", "cooldownTicks", "blacklist", "whitelist", "disabledDimensions")));
        assertFalse(names.contains("categories"), "categories are edited in the file");
    }

    @Test
    void setsValuesAndClamps() {
        ModConfig c = new ModConfig();
        assertTrue(ConfigEditor.set(c, "maxRadius", "999").ok());
        c.clamp();
        assertEquals(48, c.maxRadius);
        assertTrue(ConfigEditor.set(c, "includePlacedShulkers", "true").ok());
        assertTrue(c.includePlacedShulkers);
        assertTrue(ConfigEditor.set(c, "whitelist", "#minecraft:logs, minecraft:stone").ok());
        assertEquals(List.of("#minecraft:logs", "minecraft:stone"), c.whitelist);
    }

    @Test
    void perTickBudgetsHaveAnUpperBound() {
        ModConfig c = new ModConfig();
        c.scanBlocksPerTick = 10_000_000;
        c.maxStacksPerTick = Integer.MAX_VALUE;
        c.maxMicrosPerTick = Integer.MAX_VALUE;
        c.clamp();
        assertEquals(32768, c.scanBlocksPerTick);
        assertEquals(4096, c.maxStacksPerTick);
        assertEquals(20_000, c.maxMicrosPerTick);
        c.scanBlocksPerTick = -5;
        c.clamp();
        assertEquals(256, c.scanBlocksPerTick);
    }

    @Test
    void badInputIsRejectedUntouched() {
        ModConfig c = new ModConfig();
        assertFalse(ConfigEditor.set(c, "maxRadius", "big").ok());
        assertFalse(ConfigEditor.set(c, "enabled", "yes").ok());
        assertFalse(ConfigEditor.set(c, "categories", "x").ok());
        assertEquals(12, c.maxRadius);
        assertTrue(c.enabled);
    }

    @Test
    void clampRepairsNulls() {
        ModConfig c = new ModConfig();
        c.disabledDimensions = null;
        c.blacklist = null;
        c.whitelist = null;
        c.clamp();
        assertNotNull(c.disabledDimensions);
        assertNotNull(c.blacklist);
        assertNotNull(c.whitelist);
    }
}
