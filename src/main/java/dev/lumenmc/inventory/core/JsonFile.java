package dev.lumenmc.inventory.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.lumenmc.inventory.LumenInventory;
import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * One JSON settings file. A file that cannot be read is left alone (the last good value stays in use) and is copied to
 * {@code .broken} before anything is ever written over it.
 */
public final class JsonFile<T> {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private final Supplier<Path> path;
    private final Type type;
    private final Supplier<T> defaults;
    private final UnaryOperator<T> fix;
    private T value;
    private boolean broken;

    public JsonFile(Supplier<Path> path, Type type, Supplier<T> defaults, UnaryOperator<T> fix) {
        this.path = path;
        this.type = type;
        this.defaults = defaults;
        this.fix = fix;
    }

    public synchronized T get() {
        if (value == null) value = defaults.get();
        return value;
    }

    /** False when the file exists and cannot be read. */
    public synchronized boolean load() {
        Path file = path.get();
        if (!Files.exists(file)) {
            value = defaults.get();
            broken = false;
            save();
            return true;
        }
        try {
            T read = GSON.fromJson(Files.readString(file), type);
            if (read == null) throw new IllegalStateException("empty file");
            value = fix.apply(read);
            broken = false;
            return true;
        } catch (IOException | RuntimeException e) {
            broken = true;
            LumenInventory.LOGGER.error("Could not read {}; it is left as it is", file, e);
            return false;
        }
    }

    public synchronized void save() {
        Path file = path.get();
        try {
            if (broken) {
                ConfigFiles.backupBroken(file);
                broken = false;
            }
            Files.writeString(file, GSON.toJson(get()));
        } catch (IOException e) {
            LumenInventory.LOGGER.error("Could not write {}", file, e);
        }
    }
}
