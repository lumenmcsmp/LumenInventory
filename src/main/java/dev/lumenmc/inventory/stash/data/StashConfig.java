package dev.lumenmc.inventory.stash.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.lumenmc.inventory.stash.StashModule;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Server-side settings at config/lumeninventory/stashrange.json. Clients can never exceed these. Edit in game with /lumenstashrange. */
public final class StashConfig {
    /** What the Restock action brings into your inventory. */
    public enum RestockMode {
        /** Only tops up stacks you already carry that are not full. */
        TOP_UP,
        /** Tops up, then also brings new stacks of items you carry or just stashed, into free main-inventory slots. */
        FILL,
        /** Brings everything it can from nearby containers into free main-inventory slots (respects the blacklist). */
        TAKE_ALL
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static StashConfig instance = new StashConfig();

    /** Master switch: when false every request is refused (commands included). */
    public boolean enabled = true;
    /** Search radius (blocks) used when the player does not ask for less. */
    public int range = 32;
    /** Hard cap on the radius, whatever a client sends. */
    public int maxRange = 64;
    /** Ticks a player must wait between requests. */
    public int cooldownTicks = 10;
    /** Stack items from the hotbar too (vanilla "quick stack" keeps it by default). */
    public boolean stackHotbar = false;
    /** Quick stack keeps items in shulker boxes: it first completes the ones in the container that already hold them. */
    public boolean shulkerExtract = true;
    /** ...leaving shulkers completely filled with one single item alone. */
    public boolean shulkerSkipUniformFull = true;
    /** ...and then fills the empty shulker boxes that are already in that container (stackable items only). */
    public boolean fillEmptyShulkers = true;
    /** Quick stack also takes the loose items of your backpacks and what the shulker boxes inside them hold. */
    public boolean stackBackpack = true;
    /** Default for players who never chose: true = quick stack ignores what is inside the backpack (false keeps the old behaviour). */
    public boolean ignoreBackpackByDefault = false;
    /** Quick stack also empties the shulker boxes in your inventory. Default for players who did not choose. */
    public boolean stackInventoryShulkers = false;
    /** "This item goes in this chest": quick stack sends assigned items only to their chests. */
    public boolean assignments = true;
    /** What Restock does: TOP_UP, FILL or TAKE_ALL. */
    public RestockMode restockMode = RestockMode.FILL;
    /** Main-inventory slots Restock must leave empty when it brings new stacks (FILL / TAKE_ALL). */
    public int restockKeepFreeSlots = 0;
    /** Also let Restock put new stacks in the hotbar (FILL / TAKE_ALL). */
    public boolean restockFillHotbar = false;
    /** Show the result on the action bar after every request. */
    public boolean showMessages = true;
    /** Dimension ids (e.g. minecraft:the_end) where the mod does nothing. */
    public List<String> disabledDimensions = new ArrayList<>();
    /** Block entity types that count as storage. Add modded ids here. */
    public List<String> containerTypes = new ArrayList<>(List.of(
            "minecraft:chest", "minecraft:trapped_chest", "minecraft:barrel", "minecraft:shulker_box"));
    /** Item ids (never stacked into chests nor restocked from them). */
    public List<String> blacklist = new ArrayList<>();
    /** Enable /lumenquickstack and /lumenrestock for players without the client mod. */
    public boolean commands = true;

    public static StashConfig get() {
        return instance;
    }

    private static Path file() {
        return dev.lumenmc.inventory.core.ConfigFiles.file("stashrange.json");
    }

    private static boolean broken;

    /** True while the file on disk could not be read: it must not be written over. */
    public static boolean fileBroken() {
        return broken;
    }

    /** Reads the file (keeping defaults for anything missing), fixes bad values and writes it back. False if it is broken. */
    public static boolean load() {
        Path file = file();
        return loadFile(file);
    }

    /** {@link #load()} for an explicit file (tests). */
    public static boolean loadFile(Path file) {
        broken = false;
        try {
            if (Files.exists(file)) {
                StashConfig read = GSON.fromJson(Files.readString(file), StashConfig.class);
                if (read != null) {
                    instance = read;
                    if (read.restockMode == null) {
                        // Gson turns an unknown enum name into null; writing the file back would erase what the admin typed.
                        StashModule.LOGGER.error("{}: unknown restockMode (use TOP_UP, FILL or TAKE_ALL); using FILL and NOT rewriting the file", file);
                        instance.clamp();
                        broken = true;
                        return false;
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            // Do not write over a file the admin may be half way through editing.
            StashModule.LOGGER.error("Could not read {}, keeping the previous settings and NOT rewriting the file", file, e);
            instance.clamp();
            broken = true;
            return false;
        }
        instance.clamp();
        save(file);
        return true;
    }

    public static void save() {
        save(file());
    }

    private static void save(Path file) {
        try {
            Files.writeString(file, GSON.toJson(instance));
        } catch (IOException e) {
            StashModule.LOGGER.error("Could not write {}", file, e);
        }
    }

    /** Puts every value back into a safe range (a hand-edited file may hold anything, including nulls). */
    public void clamp() {
        maxRange = Math.max(1, Math.min(maxRange, 128));
        range = Math.max(1, Math.min(range, maxRange));
        cooldownTicks = Math.max(0, Math.min(cooldownTicks, 1200));
        restockKeepFreeSlots = Math.max(0, Math.min(restockKeepFreeSlots, 27));
        if (restockMode == null) restockMode = RestockMode.FILL;
        if (disabledDimensions == null) disabledDimensions = new ArrayList<>();
        if (containerTypes == null) containerTypes = new ArrayList<>();
        if (blacklist == null) blacklist = new ArrayList<>();
    }
}
