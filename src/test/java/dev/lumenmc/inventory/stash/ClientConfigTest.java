package dev.lumenmc.inventory.stash;

import dev.lumenmc.inventory.stash.client.ClientConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ClientConfigTest {
    @Test
    void brokenFileIsKeptAside(@TempDir Path dir) throws Exception {
        Path f = dir.resolve("lumenstashrange-client.json");
        Files.writeString(f, "{\"lockedSlots\":[9,10");
        ClientConfig.loadFile(f);
        assertEquals("{\"lockedSlots\":[9,10", Files.readString(dir.resolve("lumenstashrange-client.json.broken")));
    }
}
