package dev.lumenmc.inventory.tidyup.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.lumenmc.inventory.tidyup.logic.SortOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import dev.lumenmc.inventory.tidyup.logic.MenuPolicy;

/** Client config: config/lumeninventory/tidyup-client.json. A broken file is never overwritten. */
public final class ClientConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static ClientConfig current = new ClientConfig();
    /** The file on disk could not be read: keep a copy before the first save replaces it. */
    private static boolean loadFailed;

    public SortOrder sortOrder = SortOrder.CREATIVE;
    public SortOrder shiftSortOrder = SortOrder.QUANTITY;
    public SortOrder ctrlSortOrder = SortOrder.ALPHABET;
    public SortOrder altSortOrder = SortOrder.RAW_ID;
    public List<String> startOverrideItems = new ArrayList<>();
    public List<String> endOverrideItems = new ArrayList<>();
    /** Include the hotbar when sorting/moving the player's inventory. */
    public boolean includeHotbar = false;
    public boolean middleClickSort = true;
    /** Loose items go into shulkers that already hold them; sort puts shulkers last (server fast path only). Shulkers are never emptied. */
    public boolean useShulkers = true;
    /** Sort also orders what each shulker holds. */
    public boolean sortInsideShulkers = true;
    /** ...but leave shulkers completely filled with one single item alone. */
    public boolean shulkerExcludeUniform = true;
    /** Opt-in exception: fill/restock to inventory also take items out of the container's shulkers (only what fits). */
    public boolean unloadShulkers = false;
    /** Tint the whole locked slot red; off = only the small corner mark (config file only). */
    public boolean lockTintSlot = false;
    public boolean showButtons = true;
    public boolean buttonsHorizontal = false;
    /** The settings (gear) button on the inventory and container screens. */
    public boolean showSettingsButton = true;
    /** Which corner of the window the button strip hugs (outside the window edge). */
    public ButtonCorner buttonCorner = ButtonCorner.GRID;
    /** Colour (#RRGGBB) and opacity (0-100 %) of the lock mark, a filled circle in the slot's top-right corner. */
    public String lockMarkColor = "#D03030";
    public int lockMarkOpacity = 100;
    /** Radius of the lock mark circle in pixels (1-8). */
    public int lockMarkRadius = LockMark.DEFAULT_RADIUS;
    /** Extra pixel shift of the strip, on top of the corner. */
    public int buttonOffsetX = 0;
    public int buttonOffsetY = 0;
    /** Added to the offset above while a Traveler's Backpack window is open (move the buttons off its addon toggles). */
    public int backpackButtonOffsetX = 0;
    public int backpackButtonOffsetY = 0;

    /** GRID: with a container open, a grid at the container's top-left; in the plain inventory it acts like BOTTOM_RIGHT. */
    public enum ButtonCorner { GRID, TOP_RIGHT, BOTTOM_RIGHT, TOP_LEFT, BOTTOM_LEFT }
    /** Without the mod on the server, do the work with click packets. */
    public boolean useClientFallback = true;
    /** Hide Traveler's Backpack's own sort/transfer buttons and use LumenTidyUp's. */
    public boolean replaceBackpackSort = true;
    public int packetsPerTick = 6;
    /** Custom sort order ("item:", "tag:", "mod:" rules, first match wins). */
    public List<String> customRules = new ArrayList<>();
    /** Ticks to wait after opening a menu before an auto-sort runs. */
    public int autoOpDelay = 2;
    /** Policy per menu class name; menus not listed use the default policy. */
    public Map<String, MenuPolicy> policies = new TreeMap<>(defaultPolicies());

    private static Map<String, MenuPolicy> defaultPolicies() {
        Map<String, MenuPolicy> m = new TreeMap<>();
        for (String c : List.of("com.simibubi.create.content.equipment.toolbox.ToolboxMenu",
                "com.tiviacz.travelersbackpack.inventory.menu.BackpackSettingsMenu",
                "com.tom.storagemod.menu.CraftingTerminalMenu", "com.tom.storagemod.menu.StorageTerminalMenu"))
            m.put(c, MenuPolicy.blocked());
        return m;
    }

    public MenuPolicy policyFor(String menuClass) {
        MenuPolicy p = policies.get(menuClass);
        return p != null ? p : DEFAULT_POLICY;
    }

    private static final MenuPolicy DEFAULT_POLICY = new MenuPolicy();

    public static ClientConfig get() { return current; }

    private static Path file() { return dev.lumenmc.inventory.core.ConfigFiles.file("tidyup-client.json"); }

    public static void load() {
        try {
            if (Files.exists(file())) {
                ClientConfig c = GSON.fromJson(Files.readString(file()), ClientConfig.class);
                if (c != null) {
                    c.sanitize();
                    current = c;
                }
                loadFailed = false;
            } else {
                save();
            }
        } catch (Exception e) {
            loadFailed = true;
            dev.lumenmc.inventory.tidyup.TidyUpModule.LOGGER.error("Could not read {}; using defaults and NOT overwriting it (a copy is kept as .broken if the options are saved)", file(), e);
        }
    }

    /**
     * A hand-edited file can leave nulls (an unknown enum name or an explicit null reads as null) that would crash a key press
     * or a screen later. Everything unusable goes back to its default; valid values are kept.
     */
    public void sanitize() {
        ClientConfig d = new ClientConfig();
        if (sortOrder == null) sortOrder = d.sortOrder;
        if (shiftSortOrder == null) shiftSortOrder = d.shiftSortOrder;
        if (ctrlSortOrder == null) ctrlSortOrder = d.ctrlSortOrder;
        if (altSortOrder == null) altSortOrder = d.altSortOrder;
        startOverrideItems = cleanList(startOverrideItems);
        endOverrideItems = cleanList(endOverrideItems);
        customRules = cleanList(customRules);
        if (buttonCorner == null) buttonCorner = ButtonCorner.BOTTOM_RIGHT;
        if (LockMark.parseColor(lockMarkColor) == null) lockMarkColor = d.lockMarkColor;
        lockMarkOpacity = Math.max(0, Math.min(100, lockMarkOpacity));
        lockMarkRadius = LockMark.clampRadius(lockMarkRadius);
        packetsPerTick = Math.max(1, Math.min(200, packetsPerTick));
        autoOpDelay = Math.max(0, Math.min(200, autoOpDelay));
        if (policies == null) policies = new TreeMap<>(d.policies);
        policies.values().removeIf(java.util.Objects::isNull);
        for (MenuPolicy p : policies.values()) {
            MenuPolicy pd = new MenuPolicy();
            if (p.sort == null) p.sort = pd.sort;
            if (p.fill == null) p.fill = pd.fill;
            if (p.restock == null) p.restock = pd.restock;
            if (p.transfer == null) p.transfer = pd.transfer;
            if (p.toShulkers == null) p.toShulkers = pd.toShulkers;
            if (p.ignoredSlots == null) p.ignoredSlots = new java.util.TreeSet<>();
            p.ignoredSlots.removeIf(java.util.Objects::isNull);
        }
    }

    private static List<String> cleanList(List<String> in) {
        List<String> out = new ArrayList<>();
        if (in != null) for (String s : in) if (s != null) out.add(s);
        return out;
    }

    public static void save() {
        try {
            if (loadFailed) {
                dev.lumenmc.inventory.tidyup.logic.BrokenFile.preserve(file());
                loadFailed = false;
            }
            Files.writeString(file(), GSON.toJson(current));
        } catch (Exception e) {
            dev.lumenmc.inventory.tidyup.TidyUpModule.LOGGER.error("Could not save client config", e);
        }
    }
}
