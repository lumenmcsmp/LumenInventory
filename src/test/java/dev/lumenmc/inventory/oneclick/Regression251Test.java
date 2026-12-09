package dev.lumenmc.inventory.oneclick;

import com.mojang.blaze3d.platform.InputConstants;
import dev.lumenmc.inventory.oneclick.config.OneClickCraftingConfig;
import dev.lumenmc.inventory.oneclick.input.OneClickCraftingInput;
import dev.lumenmc.inventory.oneclick.item.SpecialItems;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.Ingredient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class Regression251Test {
   @BeforeAll
   static void boot() {
      SharedConstants.tryDetectVersion();
      Bootstrap.bootStrap();
      Items.COMPASS.builtInRegistryHolder().bindComponents(DataComponentMap.EMPTY);
   }

   private static ItemStack compass(String key) {
      ItemStack stack = new ItemStack(Items.COMPASS);
      if (key != null) {
         CompoundTag tag = new CompoundTag();
         tag.putString(key, "x");
         stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
      }
      return stack;
   }

   @Test
   void mirrorIsNotSpentAsACompass() {
      List<Ingredient> recipe = List.of(Ingredient.of(Items.COMPASS));
      assertTrue(SpecialItems.couldBeConsumed(recipe, List.of(compass("lumenmirror"))));
      assertFalse(SpecialItems.couldBeConsumed(recipe, List.of(compass(null))));
      ItemStack used = compass("lumenmirror");
      used.set(DataComponents.MAX_DAMAGE, 64);
      used.set(DataComponents.DAMAGE, 1);
      used.set(DataComponents.MAX_STACK_SIZE, 1);
      assertFalse(SpecialItems.couldBeConsumed(recipe, List.of(used)));
      // another mod's tag (LumenOwnership tags ordinary items) does not block crafting
      assertFalse(SpecialItems.couldBeConsumed(recipe, List.of(compass("lumenownership"))));
   }

   @Test
   void mouseBindingsAreNotKeyboardKeys() {
      assertEquals(InputConstants.UNKNOWN.getValue(),
         OneClickCraftingInput.keyboardCode(InputConstants.Type.MOUSE.getOrCreate(4)));
      assertEquals(4, OneClickCraftingInput.keyboardCode(InputConstants.Type.KEYBOARD.getOrCreate(4)));
   }

   @Test
   void brokenOrEmptyConfigIsKeptNotCrashed(@TempDir Path dir) throws Exception {
      for (String content : new String[] {"{not json", ""}) {
         Path file = Files.writeString(dir.resolve("c" + content.length() + ".json"), content);
         OneClickCraftingConfig.loadFrom(file);
         assertEquals(content, Files.readString(file));
         assertEquals(content, Files.readString(dir.resolve(file.getFileName() + ".broken")));
      }
   }

   @Test
   void oldConfigWithoutTheModuleSwitchStaysEnabled(@TempDir Path dir) throws Exception {
      Path file = Files.writeString(dir.resolve("o.json"), "{\"hold_repeat\":false}");
      OneClickCraftingConfig.loadFrom(file);
      assertTrue(OneClickCraftingConfig.getInstance().isEnabled());
      assertFalse(OneClickCraftingConfig.getInstance().isHoldRepeat());
   }
}
