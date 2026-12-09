package dev.lumenmc.inventory.tidyup.server;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Creative-inventory order (search tab) per item, computed lazily on the server. */
public final class ItemRanks {
    private static Map<Item, Integer> creative;

    private ItemRanks() {}

    public static synchronized int creative(ServerPlayer player, Item item) {
        if (creative == null) {
            Map<Item, Integer> m = new HashMap<>();
            try {
                CreativeModeTabs.tryRebuildTabContents(player.level().enabledFeatures(), false, player.registryAccess());
                int i = 0;
                for (ItemStack s : CreativeModeTabs.searchTab().getSearchTabDisplayItems()) m.putIfAbsent(s.getItem(), i++);
            } catch (Throwable t) {
                dev.lumenmc.inventory.tidyup.TidyUpModule.LOGGER.warn("Creative order unavailable, using registry order", t);
            }
            creative = m;
        }
        Integer r = creative.get(item);
        return r != null ? r : 100_000 + BuiltInRegistries.ITEM.getId(item);
    }

    public static synchronized void reset() { creative = null; }
}
