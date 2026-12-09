package dev.lumenmc.inventory.mixin;

import dev.lumenmc.inventory.autoshulker.logic.Overflow;
import dev.lumenmc.inventory.autoshulker.server.PlayerPrefs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Inventory.class)
public abstract class InventoryMixin {
    /**
     * "Always" mode: eligible items go to shulkers first, even with room in the inventory; the rest continues as vanilla. When
     * only full, the one case handled here is the last empty slot with a stack of empty shulkers at hand.
     */
    @Inject(method = "add(ILnet/minecraft/world/item/ItemStack;)Z", at = @At("HEAD"), cancellable = true)
    private void lumenautoshulker$before(int slot, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (slot != -1 || stack.isEmpty()) return;
        Inventory inv = (Inventory) (Object) this;
        if (!(inv.player instanceof ServerPlayer sp) || !PlayerPrefs.pickup(sp) || !Overflow.active(sp)) return;
        int moved = PlayerPrefs.of(sp).always() ? Overflow.toShulkers(sp, stack) : Overflow.beforeLastSlot(sp, stack);
        if (moved > 0 && stack.isEmpty()) cir.setReturnValue(true);
    }

    /** add(ItemStack) delegates here with slot -1 (automatic placement): whatever vanilla could not place goes to shulkers. */
    @Inject(method = "add(ILnet/minecraft/world/item/ItemStack;)Z", at = @At("RETURN"), cancellable = true)
    private void lumenautoshulker$overflow(int slot, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (slot != -1 || stack.isEmpty()) return; // fast path: everything fit
        Inventory inv = (Inventory) (Object) this;
        if (!(inv.player instanceof ServerPlayer sp) || !PlayerPrefs.pickup(sp) || !Overflow.active(sp)) return;
        // Contract of Inventory.add: true only when something was added AND the caller must not drop the rest (vanilla
        // answers false on a partial add). Callers such as handleExtraItemsCreatedOnUse drop the remainder on false only.
        if (Overflow.toShulkers(sp, stack) > 0 && stack.isEmpty()) cir.setReturnValue(true);
    }
}
