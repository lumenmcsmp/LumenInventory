package dev.lumenmc.inventory.chest.group;

public enum GroupMode {
    /** One shulker per item type (stone only, dirt only...). */
    PER_ITEM,
    /** One shulker per category (blocks, food, gear, misc). */
    BY_CATEGORY,
    /** Fill shulkers in sorted order without separating. */
    MIXED;

    public static GroupMode byOrdinal(int i) {
        GroupMode[] v = values();
        return v[Math.floorMod(i, v.length)];
    }
}
