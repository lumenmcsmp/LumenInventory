package dev.lumenmc.inventory.core;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LegacyMigrationTest {
    private static void put(Path root, String name, String text) throws IOException {
        Path f = root.resolve(name);
        Files.createDirectories(f.getParent());
        Files.writeString(f, text);
    }

    private static String read(Path root, String name) throws IOException {
        return Files.readString(root.resolve("lumeninventory").resolve(name));
    }

    @Test
    void everyFileIsCopiedFromEitherGenerationAndTheOldOneStays(@TempDir Path root) throws IOException {
        for (int generation = 1; generation <= 2; generation++) {
            Path dir = Files.createDirectories(root.resolve("gen" + generation));
            int generationIndex = generation;
            var rows = java.util.Arrays.stream(LegacyMigration.FILES).filter(r -> r.length > generationIndex).toList();
            for (String[] row : rows) put(dir, row[generationIndex], "{\"from\":\"" + row[generationIndex] + "\"}");
            List<String> done = LegacyMigration.run(dir);
            assertEquals(rows.size(), done.size(), done.toString());
            for (String[] row : rows) {
                assertEquals("{\"from\":\"" + row[generation] + "\"}", read(dir, row[0]));
                assertTrue(Files.exists(dir.resolve(row[generation])), "old file removed: " + row[generation]);
            }
        }
    }

    @Test
    void theLumenNameWinsAndAnExistingFileIsNeverReplaced(@TempDir Path root) throws IOException {
        put(root, "tidyup-server.json", "old");
        put(root, "lumentidyup-server.json", "{\"blockedMenus\":[\"net.minecraft.world.inventory.MerchantMenu\"]}");
        put(root, "lumenchesttoshulker/config.json", "{\"maxRadius\":30}");
        put(root, "chesttoshulker/config.json", "{\"maxRadius\":5}");
        LegacyMigration.run(root);
        assertTrue(read(root, "tidyup-server.json").contains("MerchantMenu"), "the live blockedMenus must survive");
        assertEquals("{\"maxRadius\":30}", read(root, "chesttoshulker.json"));

        put(root, "lumeninventory/chesttoshulker.json", "{\"maxRadius\":9}");
        assertTrue(LegacyMigration.run(root).isEmpty());
        assertEquals("{\"maxRadius\":9}", read(root, "chesttoshulker.json"));
    }

    @Test
    void stashLocksBecomeTheDefaultSetOnlyWithoutTidyUp(@TempDir Path root) throws IOException {
        Path alone = Files.createDirectories(root.resolve("alone"));
        put(alone, "lumenstashrange-client.json", "{\"lockedSlots\":[9,40]}");
        LegacyMigration.run(alone);
        assertEquals("{\"*\":[9,40]}", read(alone, "tidyup-locks.json"));

        Path both = Files.createDirectories(root.resolve("both"));
        put(both, "lumenstashrange-client.json", "{\"lockedSlots\":[9]}");
        put(both, "lumentidyup-locks.json", "{\"mp:example\":[1]}");
        LegacyMigration.run(both);
        assertEquals("{\"mp:example\":[1]}", read(both, "tidyup-locks.json"), "TidyUp's locks won before, they still do");

        Path tidyNoLocks = Files.createDirectories(root.resolve("tidy"));
        put(tidyNoLocks, "lumenstashrange-client.json", "{\"lockedSlots\":[9]}");
        put(tidyNoLocks, "lumentidyup-client.json", "{}");
        LegacyMigration.run(tidyNoLocks);
        assertFalse(Files.exists(tidyNoLocks.resolve("lumeninventory/tidyup-locks.json")));
    }

    @Test
    void rememberedChestsAreCopiedPerWorldAndOnlyOnce(@TempDir Path root) throws IOException {
        put(root, "lumenchesttracker/server-example.json", "{\"version\":1}");
        put(root, "lumenchesttracker/world-test.json", "{\"version\":2}");
        assertEquals(2, LegacyMigration.run(root).size());
        assertEquals("{\"version\":1}", read(root, "chesttracker/server-example.json"));
        assertTrue(Files.exists(root.resolve("lumenchesttracker/world-test.json")), "the old data stays");
        Files.delete(root.resolve("lumeninventory/chesttracker/world-test.json"));
        assertTrue(LegacyMigration.run(root).isEmpty(), "a file deleted to start over does not come back");
    }

    @Test
    void nothingToMigrateCreatesNothing(@TempDir Path root) {
        assertTrue(LegacyMigration.run(root).isEmpty());
        assertFalse(Files.exists(root.resolve("lumeninventory")));
    }
}
