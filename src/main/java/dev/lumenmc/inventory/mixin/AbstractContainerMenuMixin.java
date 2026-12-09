package dev.lumenmc.inventory.mixin;

import dev.lumenmc.inventory.autoshulker.logic.Overflow;
import dev.lumenmc.inventory.autoshulker.server.PlayerPrefs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerMenu.class)
public abstract class AbstractContainerMenuMixin {
    /** Shift-click about to take the last empty slot, with a stack of empty shulkers at hand: it goes into a new box. */
    @Inject(method = "doClick", at = @At("HEAD"))
    private void lumenautoshulker$beforeQuickMove(int slotIndex, int button, ContainerInput input, Player player, CallbackInfo ci) {
        Slot slot = lumenautoshulker$source(slotIndex, input, player);
        if (slot == null || !slot.mayPickup(player)) return;
        ItemStack st = slot.getItem().copy();
        if (Overflow.beforeLastSlot((ServerPlayer) player, st) > 0) {
            slot.set(st.isEmpty() ? ItemStack.EMPTY : st);
            slot.setChanged();
        }
    }

    /** The container slot a shift-click takes from, when auto shulker applies to it; null otherwise. */
    @Unique
    private Slot lumenautoshulker$source(int slotIndex, ContainerInput input, Player player) {
        if (input != ContainerInput.QUICK_MOVE || !(player instanceof ServerPlayer sp)) return null;
        if (!PlayerPrefs.shiftClick(sp) || !Overflow.active(sp)) return null;
        AbstractContainerMenu menu = (AbstractContainerMenu) (Object) this;
        if (slotIndex < 0 || slotIndex >= menu.slots.size()) return null;
        Slot slot = menu.slots.get(slotIndex);
        // Plain container slots only: never crafting results, backpack slots or the player's own inventory.
        return slot.getClass() != Slot.class || slot.container instanceof Inventory || !slot.hasItem() ? null : slot;
    }

    /** Shift-click out of a container into a full inventory: what vanilla left behind goes to shulkers. */
    @Inject(method = "doClick", at = @At("RETURN"))
    private void lumenautoshulker$quickMove(int slotIndex, int button, ContainerInput input, Player player, CallbackInfo ci) {
        Slot slot = lumenautoshulker$source(slotIndex, input, player);
        if (slot == null) return;
        ServerPlayer sp = (ServerPlayer) player;
        ItemStack st = slot.getItem();
        Inventory inv = sp.getInventory();
        if (st.isEmpty() || !Overflow.full(inv, st)) return;
        if (Overflow.toShulkers(sp, st) > 0) {
            slot.set(st.isEmpty() ? ItemStack.EMPTY : st);
            slot.setChanged();
        }
    }
}
