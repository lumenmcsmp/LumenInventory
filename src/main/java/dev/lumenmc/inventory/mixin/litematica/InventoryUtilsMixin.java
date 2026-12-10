package dev.lumenmc.inventory.mixin.litematica;

import dev.lumenmc.inventory.shulkerpick.client.ShulkerPickClient;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Litematica's Easy Place and Pick Block both end in schematicWorldPickBlock. When the item has no loose copy in the inventory
 * (so Litematica would find nothing, or with pickBlockShulkers lift a whole shulker box into the hand), ask the server to
 * bring one stack out of the shulker boxes instead. Only applied when Litematica is installed (LitematicaMixinPlugin).
 */
@Mixin(targets = "fi.dy.masa.litematica.util.InventoryUtils", remap = false)
abstract class InventoryUtilsMixin {
    @Shadow(remap = false)
    private static native int getEmptyPickBlockableHotbarSlot(Inventory inventory);

    @Shadow(remap = false)
    private static native int getPickBlockTargetSlot(Player player);

    @Inject(method = "schematicWorldPickBlock(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/Level;Lnet/minecraft/client/Minecraft;)V",
            at = @At("HEAD"), cancellable = true, remap = false)
    private static void lumeninventory$pickFromShulkers(ItemStack stack, BlockPos pos, Level schematicWorld, Minecraft mc, CallbackInfo ci) {
        if (mc.player == null || stack.isEmpty() || mc.player.isCreative()) return;
        Inventory inv = mc.player.getInventory();
        if (inv.findSlotMatchingItem(stack) != -1) return; // a loose copy: Litematica's own path
        int slot = getEmptyPickBlockableHotbarSlot(inv);
        if (slot == -1) slot = getPickBlockTargetSlot(mc.player);
        if (ShulkerPickClient.request(mc, stack, slot)) ci.cancel();
    }
}
