package dev.lumenmc.inventory.core.backpack;

import dev.lumenmc.inventory.core.ShulkerHandle;
import java.util.List;

/** The shulker boxes inside a player's backpacks (worn first, then carried). Pure interface, no mod types. */
public interface BackpackShulkers {
    /** Call once per tick before anything is read: reopens the short-lived views. */
    void begin();

    /** One handle per shulker box found right now. Call after {@link #begin()}. */
    List<ShulkerHandle> handles();
}
