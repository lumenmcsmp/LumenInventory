package dev.lumenmc.inventory.oneclick.input;

import dev.lumenmc.inventory.mixin.oneclick.KeyMappingAccessor;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;

public class InputBindingImpl implements InputBinding<KeyMapping> {
   private final String id;
   private KeyMapping bind;

   public InputBindingImpl(String id) {
      this.id = id;
   }

   @Override
   public String getId() {
      return id;
   }

   @Override
   public boolean isDown() {
      return OneClickCraftingInput.isKeyDown(OneClickCraftingInput.keyboardCode(((KeyMappingAccessor) bind).getKey()));
   }

   @Override
   public boolean guard(int keycode) {
      return !matches(keycode);
   }

   @Override
   public boolean matches(int keycode) {
      int bound = OneClickCraftingInput.keyboardCode(((KeyMappingAccessor) bind).getKey());
      return bound != InputConstants.UNKNOWN.getValue() && bound == keycode;
   }

   @Override
   public void setBind(KeyMapping bind) {
      this.bind = bind;
   }

   @Override
   public void setKey(int keycode) {
      this.bind.setKey(InputConstants.Type.KEYBOARD.getOrCreate(keycode));
   }
}
