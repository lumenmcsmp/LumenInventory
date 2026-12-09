package dev.lumenmc.inventory.tidyup.server;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Server master config: config/lumeninventory/tidyup-server.json. A broken file is never overwritten. */
public final class ServerConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static ServerConfig current = new ServerConfig();
    /** The file on disk could not be read: keep a copy before the first save replaces it. */
    private static boolean loadFailed;

    public boolean enabled = true;
    public int cooldownTicks = 2;
    /** LumenBackpacks installed: refill a hotbar slot whose last item was used up from the player's backpacks. */
    public boolean backpackRefill = true;
    /** ...also from the shulker boxes inside those backpacks. */
    public boolean backpackRefillShulkers = true;
    /** ...and let Fill stacks / Restock in the plain inventory pull from the backpacks (and their shulkers if allowed above). */
    public boolean backpackRefillOnAction = true;
    /** Menu class names (fully qualified) where LumenTidyUp never acts. */
    public List<String> blockedMenus = new ArrayList<>(List.of(
            "com.simibubi.create.content.equipment.toolbox.ToolboxMenu",
            "com.tiviacz.travelersbackpack.inventory.menu.BackpackSettingsMenu",
            "com.tom.storagemod.menu.CraftingTerminalMenu",
            "com.tom.storagemod.menu.StorageTerminalMenu"));

    public static ServerConfig get() { return current; }

    /** Fills in what a hand-edited or partial file can leave unusable (null lists, absurd cooldowns). */
    public void sanitize() {
        if (blockedMenus == null) blockedMenus = new ArrayList<>();
        blockedMenus.removeIf(java.util.Objects::isNull);
        cooldownTicks = Math.max(0, Math.min(200, cooldownTicks));
    }

    public static void save() {
        try {
            Path file = dev.lumenmc.inventory.core.ConfigFiles.file("tidyup-server.json");
            if (loadFailed) {
                dev.lumenmc.inventory.tidyup.logic.BrokenFile.preserve(file);
                loadFailed = false;
            }
            Files.writeString(file, GSON.toJson(current));
        } catch (Exception e) {
            dev.lumenmc.inventory.tidyup.TidyUpModule.LOGGER.error("Could not save server config", e);
        }
    }

    public static void load() {
        Path file = dev.lumenmc.inventory.core.ConfigFiles.file("tidyup-server.json");
        try {
            if (Files.exists(file)) {
                ServerConfig c = GSON.fromJson(Files.readString(file), ServerConfig.class);
                if (c != null) {
                    c.sanitize();
                    current = c;
                }
                loadFailed = false;
            } else {
                Files.writeString(file, GSON.toJson(current));
            }
        } catch (Exception e) {
            loadFailed = true;
            dev.lumenmc.inventory.tidyup.TidyUpModule.LOGGER.error("Could not read {}; keeping the current values and NOT overwriting it (a copy is kept as .broken if a command saves)", file, e);
        }
    }
}
