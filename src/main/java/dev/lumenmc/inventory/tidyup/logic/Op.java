package dev.lumenmc.inventory.tidyup.logic;

/** Operations a client can request. Ids are sent over the wire. */
public enum Op {
    SORT(0), STACK_FILL(1), RESTOCK(2), TRANSFER(3), TO_SHULKERS(4);

    public final int id;

    Op(int id) { this.id = id; }

    public static Op byId(int id) {
        for (Op o : values()) if (o.id == id) return o;
        return null;
    }
}
