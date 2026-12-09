package dev.lumenmc.inventory.tidyup.client;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Creative-inventory rank per item for the client fallback. */
public final class ClientRanks {
    private static Map<Item, Integer> ranks;

    private ClientRanks() {}

    public static int creative(Item item) {
        if (ranks == null) {
            Map<Item, Integer> m = new HashMap<>();
            Minecraft mc = Minecraft.getInstance();
            try {
                if (mc.level != null) {
                    CreativeModeTabs.tryRebuildTabContents(mc.level.enabledFeatures(), false, mc.level.registryAccess());
                    int i = 0;
                    for (ItemStack s : CreativeModeTabs.searchTab().getSearchTabDisplayItems()) m.putIfAbsent(s.getItem(), i++);
                }
            } catch (Throwable t) {
                dev.lumenmc.inventory.tidyup.TidyUpModule.LOGGER.warn("Creative order unavailable on client", t);
            }
            ranks = m;
        }
        Integer r = ranks.get(item);
        return r != null ? r : 100_000 + BuiltInRegistries.ITEM.getId(item);
    }

    public static void reset() { ranks = null; }
}
