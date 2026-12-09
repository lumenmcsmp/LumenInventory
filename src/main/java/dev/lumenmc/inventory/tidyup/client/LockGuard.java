package dev.lumenmc.inventory.tidyup.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Decides whether a click, swap or drop would touch a locked slot. Held bypass key lets everything through. */
public final class LockGuard {
    static KeyMapping lockKey, bypassKey;

    private LockGuard() {}

    public static boolean down(KeyMapping k) {
        if (k == null) return false;
        InputConstants.Key key = KeyMappingHelper.getBoundKeyOf(k);
        return key.getType() == InputConstants.Type.KEYBOARD && key.getValue() > 0 && InputConstants.isKeyDown(key.getValue());
    }

    public static boolean bypass() { return down(bypassKey); }

    /** A locked slot only protects the stack it holds: an empty locked slot is just reserved, not blocked. */
    private static boolean protectedSlot(Inventory inv, int containerSlot) {
        return LockStore.isLocked(containerSlot) && !inv.getItem(containerSlot).isEmpty();
    }

    /** True if this container click must be cancelled. */
    public static boolean blocks(Player player, int containerId, int slotIndex, int button, ContainerInput input) {
        AbstractContainerMenu menu = player.containerMenu;
        if (menu.containerId != containerId || bypass()) return false;
        Inventory inv = player.getInventory();
        if (input == ContainerInput.SWAP && ((button >= 0 && button < 9) || button == 40) && protectedSlot(inv, button)) return true;
        if (input == ContainerInput.PICKUP_ALL) {
            ItemStack carried = menu.getCarried();
            for (Slot s : menu.slots) {
                if (s.container == inv && protectedSlot(inv, s.getContainerSlot())
                        && ItemStack.isSameItemSameComponents(s.getItem(), carried)) return true;
            }
            return false;
        }
        if (slotIndex < 0 || slotIndex >= menu.slots.size()) return false;
        Slot slot = menu.slots.get(slotIndex);
        return slot.container == inv && protectedSlot(inv, slot.getContainerSlot());
    }

    /** True if dropping the selected hotbar item from the world must be cancelled. */
    public static boolean blocksWorldDrop(Player player) {
        return !bypass() && protectedSlot(player.getInventory(), player.getInventory().getSelectedSlot());
    }
}
