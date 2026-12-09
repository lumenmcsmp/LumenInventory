package dev.lumenmc.inventory.core;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

/** Every config of the mod lives in config/lumeninventory/. */
public final class ConfigFiles {
    private ConfigFiles() {}

    public static Path dir() {
        Path d = FabricLoader.getInstance().getConfigDir().resolve("lumeninventory");
        try {
            Files.createDirectories(d);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return d;
    }

    public static Path file(String name) {
        return dir().resolve(name);
    }

    /**
     * A config we could not read must not be silently replaced by defaults the next time we save: it is copied to
     * {@code <name>.broken} ({@code .broken.1}, ...) first. Returns the copy, or null when there was nothing to copy.
     */
    public static Path backupBroken(Path file) throws IOException {
        if (!Files.isRegularFile(file)) return null;
        Path to = file.resolveSibling(file.getFileName() + ".broken");
        for (int i = 1; Files.exists(to); i++) to = file.resolveSibling(file.getFileName() + ".broken." + i);
        Files.copy(file, to);
        return to;
    }
}
