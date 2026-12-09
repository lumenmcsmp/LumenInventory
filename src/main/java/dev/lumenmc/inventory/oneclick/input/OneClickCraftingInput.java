package dev.lumenmc.inventory.oneclick.input;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;

import java.util.Arrays;
import java.util.List;

public class OneClickCraftingInput {
   public final DropBinding drop;
   public final InputBindingImpl toggleHold;
   public final InputBindingImpl repeatLast;

   public OneClickCraftingInput() {
      drop = new DropBinding();
      toggleHold = new InputBindingImpl(
         "key.lumenoneclickcrafting.toggle_hold"
      );
      repeatLast = new InputBindingImpl(
         "key.lumenoneclickcrafting.repeat_last"
      );
   }

   public void registerBindings(KeyMapping.Category category) {
      List<InputBindingImpl> bindings = Arrays.asList(toggleHold, repeatLast);
      for (InputBindingImpl binding : bindings) {
         KeyMapping mapping = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            binding.getId(),
            InputConstants.Type.KEYBOARD,
            InputConstants.UNKNOWN.getValue(),
            category
         ));
         binding.setBind(mapping);
      }
   }

   /** The keyboard code of a binding; UNKNOWN for mouse bindings, whose numbers mean other keys on the keyboard. */
   public static int keyboardCode(InputConstants.Key key) {
      return key.getType() == InputConstants.Type.KEYBOARD ? key.getValue() : InputConstants.UNKNOWN.getValue();
   }

   public static boolean isKeyDown(int keycode) {
      return keycode != InputConstants.UNKNOWN.getValue() && InputConstants.isKeyDown(keycode);
   }

   public boolean isShiftDown() {
      return isKeyDown(InputConstants.KEY_LSHIFT) || isKeyDown(InputConstants.KEY_RSHIFT);
   }

   public boolean isControlDown() {
      return isKeyDown(InputConstants.KEY_LCONTROL) || isKeyDown(InputConstants.KEY_RCONTROL);
   }

   public boolean isAltDown() {
      return isKeyDown(InputConstants.KEY_LALT) || isKeyDown(InputConstants.KEY_RALT);
   }
}
