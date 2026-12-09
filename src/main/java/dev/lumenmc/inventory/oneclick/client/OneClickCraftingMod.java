package dev.lumenmc.inventory.oneclick.client;

import dev.lumenmc.inventory.oneclick.config.OneClickCraftingConfig;
import dev.lumenmc.inventory.oneclick.input.OneClickCraftingInput;
import dev.lumenmc.inventory.oneclick.inventory.OneClickInventory;
import dev.lumenmc.inventory.oneclick.recipebook.OneClickRecipeBook;
import dev.lumenmc.inventory.oneclick.stonecutter.OneClickStonecutter;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.slf4j.Logger;

import java.util.function.Supplier;


@Environment(EnvType.CLIENT)
public class OneClickCraftingMod {

   private static final Logger LOGGER = dev.lumenmc.inventory.LumenInventory.LOGGER;
   private static OneClickCraftingMod INSTANCE;

   public static void debug(String message) {
      debug(message, () -> true);
   }

   public static void debug(String message, Supplier<Boolean> condition) {
      if (INSTANCE != null && INSTANCE.config.isDebugLogging() && condition.get()) {
         LOGGER.info("[OCC] {}", message);
      }
   }

   public final FreezeController freeze = new FreezeController();
   public OneClickCraftingConfig config;
   public OneClickCraftingInput input;
   public OneClickCraftingHandler craftingHandler;
   public OneClickStonecuttingHandler stonecuttingHandler;
   public OneClickInventory inventory;
   public OneClickRecipeBook recipeBook;
   public OneClickStonecutter stonecutter;

   public static OneClickCraftingMod getInstance() {
      return INSTANCE;
   }

   public static void init(net.minecraft.client.KeyMapping.Category category) {
      new OneClickCraftingMod().start(category);
   }

   private void start(net.minecraft.client.KeyMapping.Category category) {
      INSTANCE = this;
      OneClickCraftingConfig.loadModConfig();
      config = OneClickCraftingConfig.getInstance();
      inventory = OneClickInventory.getInstance();
      recipeBook = OneClickRecipeBook.getInstance();
      stonecutter = OneClickStonecutter.getInstance();
      input = new OneClickCraftingInput();
      input.registerBindings(category);
      craftingHandler = new OneClickCraftingHandler(this);
      craftingHandler.onInitialize();
      stonecuttingHandler = new OneClickStonecuttingHandler(this);
      stonecuttingHandler.onInitialize();
   }

}
