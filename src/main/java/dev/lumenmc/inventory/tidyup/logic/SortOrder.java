package dev.lumenmc.inventory.tidyup.logic;

/** Sort orders, same set as ClientSort. Ids are sent over the wire. */
public enum SortOrder {
    CREATIVE(0), QUANTITY(1), ALPHABET(2), RAW_ID(3), CUSTOM(4);

    public final int id;

    SortOrder(int id) { this.id = id; }

    public static SortOrder byId(int id) {
        for (SortOrder o : values()) if (o.id == id) return o;
        return CREATIVE;
    }
}
