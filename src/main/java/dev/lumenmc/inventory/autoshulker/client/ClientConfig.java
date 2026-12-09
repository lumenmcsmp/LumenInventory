package dev.lumenmc.inventory.autoshulker.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.lumenmc.inventory.autoshulker.AutoShulkerModule;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Per-player settings at config/lumeninventory/autoshulker-client.json. The first six (and the filter) are sent to the server. */
public final class ClientConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static ClientConfig instance = new ClientConfig();

    public boolean autoPickup = true;
    public boolean shiftClick = true;
    /** Leave shulkers in locked slots alone. */
    public boolean skipLockedBoxes = true;
    /** Store eligible pickups even when the inventory is not full (default: only when full). */
    public boolean alwaysStore = false;
    /** 0 = no filter, 1 = only the listed items (allow list), 2 = everything but the listed (deny list). */
    public int filterMode = 0;
    /** Item ids ("minecraft:stone") and item tags ("#minecraft:logs"). */
    public java.util.List<String> filterEntries = new java.util.ArrayList<>();
    public boolean actionBar = true;
    public boolean sound = false;

    public static ClientConfig get() { return instance; }

    private static Path file() { return dev.lumenmc.inventory.core.ConfigFiles.file("autoshulker-client.json"); }

    /** The file on disk could not be parsed: the first save copies it to .broken before writing. */
    private static boolean brokenOnDisk;

    public static void load() {
        try {
            if (Files.exists(file())) {
                ClientConfig read = GSON.fromJson(Files.readString(file()), ClientConfig.class);
                if (read != null) {
                    if (read.filterEntries == null) read.filterEntries = new java.util.ArrayList<>();
                    instance = read;
                } else {
                    brokenOnDisk = true;
                }
            }
        } catch (IOException | RuntimeException e) {
            brokenOnDisk = true;
            AutoShulkerModule.LOGGER.error("Could not read {}, using defaults (the file is kept as .broken before it is overwritten)", file(), e);
        }
    }

    public static void save() {
        try {
            if (brokenOnDisk) {
                java.nio.file.Path copy = dev.lumenmc.inventory.core.ConfigFiles.backupBroken(file());
                AutoShulkerModule.LOGGER.warn("Saved over a broken config; the old text is in {}", copy);
                brokenOnDisk = false;
            }
            Files.writeString(file(), GSON.toJson(instance));
        } catch (IOException e) {
            AutoShulkerModule.LOGGER.error("Could not write {}", file(), e);
        }
    }

    public static dev.lumenmc.inventory.autoshulker.logic.ItemFilter filter() {
        return new dev.lumenmc.inventory.autoshulker.logic.ItemFilter(instance.filterMode, instance.filterEntries);
    }

    /** The slot locks, as the server expects them. */
    public static long tidyMask() {
        return dev.lumenmc.inventory.tidyup.client.LockStore.mask();
    }
}
