package dev.lumenmc.inventory.tidyup.logic;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * A config file we could not read must not be silently replaced by defaults the next time we save: the user's hand edits
 * would be lost. Before the first save after a failed load the file is copied to {@code <name>.broken} (never overwriting an
 * earlier copy), so the player can fix it and put it back.
 */
public final class BrokenFile {
    private BrokenFile() {}

    /** Copies {@code file} to {@code file.broken} unless that copy exists already. Returns true when a copy was made. */
    public static boolean preserve(Path file) {
        Path copy = file.resolveSibling(file.getFileName() + ".broken");
        try {
            if (!Files.isRegularFile(file) || Files.exists(copy)) return false;
            Files.copy(file, copy);
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}
