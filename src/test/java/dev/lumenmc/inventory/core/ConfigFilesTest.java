package dev.lumenmc.inventory.core;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigFilesTest {
    @Test
    void backupBrokenKeepsTheUserText(@TempDir Path dir) throws IOException {
        Path f = dir.resolve("c.json");
        assertNull(ConfigFiles.backupBroken(f));
        Files.writeString(f, "{ broken");
        Path one = ConfigFiles.backupBroken(f);
        Path two = ConfigFiles.backupBroken(f);
        assertNotEquals(one, two);
        assertEquals("{ broken", Files.readString(one));
        assertEquals("{ broken", Files.readString(two));
    }
}
