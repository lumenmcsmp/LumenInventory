package dev.lumenmc.inventory.mixin;

import dev.lumenmc.inventory.tidyup.client.LockGuard;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lowest common point for every inventory click and drop, so other mods (Mouse Tweaks etc.) cannot bypass locks. */
@Mixin(MultiPlayerGameMode.class)
public class MultiPlayerGameModeMixin {
    @Inject(method = "handleContainerInput", at = @At("HEAD"), cancellable = true)
    private void lumeninventory$lockedClick(int containerId, int slot, int button, ContainerInput input, Player player, CallbackInfo ci) {
        if (LockGuard.blocks(player, containerId, slot, button, input)) ci.cancel();
    }

    @Inject(method = "dropItem", at = @At("HEAD"), cancellable = true)
    private void lumeninventory$lockedDrop(LocalPlayer player, boolean all, CallbackInfo ci) {
        if (LockGuard.blocksWorldDrop(player)) ci.cancel();
    }
}
