package dev.lumenmc.inventory.stash;

import dev.lumenmc.inventory.stash.data.StashConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class StashConfigTest {
    @Test
    void unknownRestockModeIsReportedAndFileKeptAsTyped(@TempDir Path dir) throws Exception {
        Path f = dir.resolve("lumenstashrange.json");
        String typed = "{\"restockMode\":\"TAKEALL\",\"range\":12}";
        Files.writeString(f, typed);
        StashConfig.loadFile(f);
        assertEquals(StashConfig.RestockMode.FILL, StashConfig.get().restockMode);
        assertEquals(typed, Files.readString(f), "the admin's file must not be rewritten");
    }

    @Test
    void brokenJsonKeepsFile(@TempDir Path dir) throws Exception {
        Path f = dir.resolve("lumenstashrange.json");
        Files.writeString(f, "{\"range\": ");
        StashConfig.loadFile(f);
        assertEquals("{\"range\": ", Files.readString(f));
    }

    @Test
    void validFileIsCompletedWithDefaults(@TempDir Path dir) throws Exception {
        Path f = dir.resolve("lumenstashrange.json");
        Files.writeString(f, "{\"range\":12,\"restockMode\":\"TOP_UP\"}");
        StashConfig.loadFile(f);
        assertEquals(12, StashConfig.get().range);
        assertTrue(Files.readString(f).contains("maxRange"));
    }
}
