package dev.lumenmc.inventory.client;

import dev.lumenmc.inventory.LumenInventory;
import dev.lumenmc.inventory.chest.ChestClient;
import dev.lumenmc.inventory.autoshulker.client.AutoShulkerClient;
import dev.lumenmc.inventory.stash.client.StashClient;
import dev.lumenmc.inventory.tidyup.client.TidyUpClient;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

/** Client entrypoint. All keys share one category and are unbound; their names are those of the old mods, so bindings survive. */
public class LumenInventoryClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(LumenInventory.ID, "main"));
        TidyUpClient.init(category);
        StashClient.init(category);
        AutoShulkerClient.init();
        dev.lumenmc.inventory.restock.client.RestockClient.init();
        dev.lumenmc.inventory.craft.client.CraftClient.init();
        dev.lumenmc.inventory.shulkerpick.client.ShulkerPickClient.init();
        ChestClient.init(category);
        dev.lumenmc.inventory.tracker.client.TrackerClient.init(category);
        dev.lumenmc.inventory.oneclick.client.OneClickCraftingMod.init(category);
    }
}
