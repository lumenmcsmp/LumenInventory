package dev.lumenmc.inventory.stash;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lumenmc.inventory.stash.assign.AssignmentStore;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AssignmentStoreTest {
    @TempDir
    Path dir;

    private static AssignmentStore.Chest chest() {
        AssignmentStore.Chest c = new AssignmentStore.Chest();
        c.dim = "minecraft:overworld";
        c.x = 1;
        c.other = new int[]{2, 0, 0};
        c.global = new AssignmentStore.Rule();
        c.global.items.add("minecraft:dirt");
        return c;
    }

    @Test
    void savesAndLoadsWithoutLeftovers() throws Exception {
        Path file = dir.resolve("lumeninventory/assignments.json");
        AssignmentStore s = AssignmentStore.load(file);
        assertFalse(s.broken());
        s.chests().add(chest());
        assertTrue(s.save());
        AssignmentStore again = AssignmentStore.load(file);
        assertEquals("minecraft:dirt", again.find("minecraft:overworld", 2, 0, 0).global.items.get(0));
        try (var files = Files.list(file.getParent())) {
            assertEquals(1, files.count());
        }
        again.chests().get(0).setRule(null, new AssignmentStore.Rule());
        assertTrue(again.save());
        assertTrue(AssignmentStore.load(file).chests().isEmpty());
    }

    @Test
    void aBrokenFileIsNeverWritten() throws Exception {
        for (String bad : new String[]{"{", "", "[]", "{\"version\":2,\"chests\":[]}", "{\"chests\":[{}]}", "{\"chests\":[null]}",
                "{\"chests\":[{\"dim\":\"a\",\"other\":[1]}]}"}) {
            Path file = dir.resolve("assignments.json");
            Files.writeString(file, bad);
            AssignmentStore s = AssignmentStore.load(file);
            assertTrue(s.broken(), bad);
            s.chests().add(chest());
            assertFalse(s.save(), bad);
            assertEquals(bad, Files.readString(file));
        }
    }
}
