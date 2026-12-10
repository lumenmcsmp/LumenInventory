package dev.lumenmc.inventory;

import dev.lumenmc.inventory.autoshulker.AutoShulkerModule;
import dev.lumenmc.inventory.chest.ChestModule;
import dev.lumenmc.inventory.core.LegacyMigration;
import dev.lumenmc.inventory.stash.StashModule;
import dev.lumenmc.inventory.tidyup.TidyUpModule;
import java.util.List;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;

/** One mod, independent modules: each has its own config with its own {@code enabled} switch. */
public class LumenInventory implements ModInitializer {
    public static final String ID = "lumeninventory";
    public static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger(ID);

    @Override
    public void onInitialize() {
        // before any module reads its config
        List<String> copied = LegacyMigration.run(FabricLoader.getInstance().getConfigDir());
        if (!copied.isEmpty()) LOGGER.info("Copied the settings of the old mods into config/lumeninventory/: {}", copied);
        TidyUpModule.init();
        StashModule.init();
        AutoShulkerModule.init();
        ChestModule.init();
        dev.lumenmc.inventory.restock.RestockModule.init();
        dev.lumenmc.inventory.craft.CraftModule.init();
        dev.lumenmc.inventory.shulkerpick.ShulkerPickModule.init();
    }
}
