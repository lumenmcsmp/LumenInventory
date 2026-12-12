package dev.lumenmc.inventory.autoshulker.server;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.lumenmc.inventory.autoshulker.AutoShulkerModule;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Server rules, config/lumeninventory/autoshulker-server.json. A broken file is never overwritten: defaults are used until it is fixed. */
public final class ServerConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static volatile ServerConfig current = new ServerConfig();

    public boolean enabled = true;
    /** Store items that would not fit when picked up. */
    public boolean autoPickup = true;
    /** Store the leftover of a shift-click out of a container when the inventory is full. */
    public boolean shiftClick = true;
    /** Also use the shulkers inside the worn or carried LumenBackpacks backpack (needs that mod; ignored without it). */
    public boolean useBackpackShulkers = true;
    /** With useBackpackShulkers: try the backpack's shulkers before the inventory ones (default: inventory first). */
    public boolean backpackFirst = false;
    /** Take one box off a stack of empty shulkers when a slot is free for it and no other shulker has room. */
    public boolean peelStacks = true;
    /** Dimension ids where the mod does nothing, e.g. "minecraft:the_end". */
    public List<String> disabledDimensions = new ArrayList<>();

    /** Most entries a player's item filter may have (the server cuts longer lists). */
    public int maxFilterEntries = dev.lumenmc.inventory.autoshulker.logic.ItemFilter.MAX_ENTRIES;

    public int filterLimit() { return Math.max(0, Math.min(maxFilterEntries, 1000)); }

    public static ServerConfig get() { return current; }

    private static Path file() { return dev.lumenmc.inventory.core.ConfigFiles.file("autoshulker-server.json"); }

    /** True while the file on disk could not be parsed: it is never overwritten until a load succeeds. */
    private static boolean brokenOnDisk;
    private static boolean loadedOnce;

    /** Loads the file. Returns false when it is broken: the previous settings stay (defaults on the first load) and the file is left alone. */
    public static synchronized boolean load() {
        Path f = file();
        if (!Files.exists(f)) {
            current = new ServerConfig();
            brokenOnDisk = false;
            loadedOnce = true;
            save();
            return true;
        }
        try {
            ServerConfig c = GSON.fromJson(Files.readString(f), ServerConfig.class);
            if (c == null) throw new IllegalStateException("empty file");
            if (c.disabledDimensions == null) c.disabledDimensions = new ArrayList<>();
            current = c;
            brokenOnDisk = false;
            loadedOnce = true;
            return true;
        } catch (IOException | RuntimeException e) {
            brokenOnDisk = true;
            if (!loadedOnce) current = new ServerConfig();
            loadedOnce = true;
            AutoShulkerModule.LOGGER.error("Broken {}, using {} and leaving the file untouched (fix it, then /lumen autoshulker reload)", f,
                    "the previous settings or defaults", e);
            return false;
        }
    }

    /** Writes the config. Refuses (returns false) while the file on disk is broken, so the user's text is never overwritten. */
    public static synchronized boolean save() {
        if (brokenOnDisk) {
            AutoShulkerModule.LOGGER.error("Not saving: {} is broken. Fix it and run /lumen autoshulker reload.", file());
            return false;
        }
        try {
            Files.writeString(file(), GSON.toJson(current));
            return true;
        } catch (IOException e) {
            AutoShulkerModule.LOGGER.error("Could not save config", e);
            return false;
        }
    }

    public boolean activeIn(String dimensionId) { return enabled && !disabledDimensions.contains(dimensionId); }
}
