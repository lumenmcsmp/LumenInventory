package dev.lumenmc.inventory.tidyup.logic;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BrokenFileTest {
    @Test
    void keepsACopyOfTheUnreadableFileAndNeverReplacesAnEarlierCopy(@TempDir Path dir) throws Exception {
        Path f = dir.resolve("lumentidyup-server.json");
        Files.writeString(f, "{ broken by hand");
        assertTrue(BrokenFile.preserve(f));
        assertEquals("{ broken by hand", Files.readString(dir.resolve("lumentidyup-server.json.broken")));
        // the user fixes it differently and it breaks again: the first copy is kept
        Files.writeString(f, "{ broken again");
        assertFalse(BrokenFile.preserve(f));
        assertEquals("{ broken by hand", Files.readString(dir.resolve("lumentidyup-server.json.broken")));
        assertEquals("{ broken again", Files.readString(f)); // the original is left for the caller to overwrite
    }

    @Test
    void missingFileIsNotAnError(@TempDir Path dir) {
        assertFalse(BrokenFile.preserve(dir.resolve("nope.json")));
    }
}
