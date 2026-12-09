package dev.lumenmc.inventory.tracker.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.lumenmc.inventory.LumenInventory;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Settings at config/lumeninventory/chesttracker.json, edited from the options screen (Mod Menu, or the Options button of the search screen). */
public final class ClientConfig {
    public static final int DEFAULT_HIGHLIGHT = 15;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static ClientConfig instance = new ClientConfig();

    /** The module switch: off means nothing is remembered and there is no button or key. */
    public boolean enabled = true;
    /** Small "Find" button on the inventory and container screens (LumenUI can move or hide it). */
    public boolean showButton = true;
    /** How long a highlighted container stays outlined. */
    public int highlightSeconds = DEFAULT_HIGHLIGHT;
    /** 0 = written before the default highlight time changed from 120 to 15 seconds. */
    public int settingsVersion = 0;
    /** Forget remembered containers that are no longer there when their chunk is loaded (broken chests). */
    public boolean forgetBroken = true;
    /** LumenMC panel source. Off by default. */
    public boolean panelEnabled = false;
    public String panelUrl = "";
    /** Personal access token of the panel ("slc_..."). Stored in plain text in this file, like the panel mod does. */
    public String panelToken = "";

    public static ClientConfig get() { return instance; }

    private static Path file() { return dev.lumenmc.inventory.core.ConfigFiles.file("chesttracker.json"); }

    public static void load() {
        try {
            if (Files.exists(file())) {
                ClientConfig read = GSON.fromJson(Files.readString(file()), ClientConfig.class);
                if (read != null) instance = read;
                boolean migrated = instance.migrate();
                instance.fix();
                if (migrated) save();
            }
        } catch (IOException | RuntimeException e) {
            LumenInventory.LOGGER.error("Could not read {}, using defaults (the old file is kept as .broken)", file(), e);
            try {
                Files.copy(file(), file().resolveSibling("chesttracker.json.broken"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException ignored) {
                // the copy is a courtesy
            }
            instance = new ClientConfig();
        }
    }

    /** Once: the old default of 120 s becomes the new one; any other value was chosen by the player. */
    boolean migrate() {
        if (settingsVersion >= 1) return false;
        if (highlightSeconds == 120) highlightSeconds = DEFAULT_HIGHLIGHT;
        settingsVersion = 1;
        return true;
    }

    /** Null strings and out-of-range numbers from a hand-edited file. */
    private void fix() {
        if (panelUrl == null) panelUrl = "";
        if (panelToken == null) panelToken = "";
        highlightSeconds = Math.max(10, Math.min(highlightSeconds, 900));
    }

    public static void save() {
        try {
            instance.settingsVersion = 1;
            Files.writeString(file(), GSON.toJson(instance));
        } catch (IOException e) {
            LumenInventory.LOGGER.error("Could not write {}", file(), e);
        }
    }
}
