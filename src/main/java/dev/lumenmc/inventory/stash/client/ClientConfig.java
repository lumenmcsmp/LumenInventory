package dev.lumenmc.inventory.stash.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.lumenmc.inventory.stash.StashModule;
import dev.lumenmc.inventory.tidyup.client.LockStore;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Per-player settings at config/lumeninventory/stashrange-client.json. */
public final class ClientConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static ClientConfig instance = new ClientConfig();

    /** Play the flying-item particles and the pickup sound. */
    public boolean animation = true;
    /** Play the pickup sound after a quick stack or restock. */
    public boolean sound = true;
    /** Quick stack also takes from your backpack and the shulker boxes in it. */
    public boolean stackBackpack = true;
    /** Quick stack also empties the shulker boxes in your inventory. */
    public boolean stackInventoryShulkers = false;
    /** Show the panel button next to the quick stack and restock ones in the inventory. */
    public boolean showPanelButton = true;
    /** The player saved the options once, so the backpack and shulker choices are sent to the server (else its defaults apply). */
    public boolean prefsChosen = false;
    /** The unload button was already set to hidden once (first run), so the player's later choice is respected. */
    public boolean unloadButtonSeeded = false;

    /** True when the server should hear these choices: saved from the options, or already different from the stock values. */
    public boolean sendsPrefs() {
        return prefsChosen || !stackBackpack || stackInventoryShulkers;
    }

    public static ClientConfig get() {
        return instance;
    }

    private static Path file() {
        return dev.lumenmc.inventory.core.ConfigFiles.file("stashrange-client.json");
    }

    public static void load() {
        loadFile(file());
    }

    /** {@link #load()} for an explicit file (tests). A broken file is copied aside, because the next save replaces it. */
    public static void loadFile(Path file) {
        try {
            if (Files.exists(file)) {
                ClientConfig read = GSON.fromJson(Files.readString(file), ClientConfig.class);
                if (read != null) instance = read;
            }
        } catch (IOException | RuntimeException e) {
            Path backup = file.resolveSibling(file.getFileName() + ".broken");
            StashModule.LOGGER.error("Could not read {}, using defaults; a copy is kept at {}", file, backup, e);
            try {
                Files.copy(file, backup, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException copy) {
                StashModule.LOGGER.error("Could not back up {}", file, copy);
            }
        }
    }

    public static void save() {
        try {
            Files.writeString(file(), GSON.toJson(instance));
        } catch (IOException e) {
            StashModule.LOGGER.error("Could not write {}", file(), e);
        }
    }

    /** Mask sent with every request: the locks are the sorting module's, one set for everything. */
    public long lockedMask() {
        long l = LockStore.mask();
        // bit 36 there = offhand, bit 40 here
        return (l & (1L << 36)) != 0 ? (l & ~(1L << 36)) | (1L << 40) : l;
    }

    public boolean isLocked(int slot) {
        return LockStore.isLocked(slot);
    }

    /** Toggles a slot lock. False when that slot cannot be locked. */
    public boolean toggleLock(int slot) {
        if (!dev.lumenmc.inventory.stash.client.gui.LockGrid.lockable(slot)) return false;
        LockStore.toggle(slot);
        return true;
    }

    public int lockCount() {
        return Long.bitCount(LockStore.mask());
    }

    public void clearLocks() {
        LockStore.clear();
    }
}
