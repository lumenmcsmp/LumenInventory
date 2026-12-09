package dev.lumenmc.inventory.mixin;

import dev.lumenmc.inventory.tidyup.client.TidyUpClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Draws the lock marks right before the carried item and the tooltip. They used to be drawn in afterExtract, which runs after the
 * tooltip, so they covered item previews such as the shulker contents of Easy Shulker Boxes.
 */
@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenMixin {
    @Inject(method = "extractRenderState",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;extractCarriedItem(Lnet/minecraft/client/gui/GuiGraphicsExtractor;II)V"))
    private void lumeninventory$drawLocks(GuiGraphicsExtractor g, int mx, int my, float dt, CallbackInfo ci) {
        AbstractContainerScreen<?> self = (AbstractContainerScreen<?>) (Object) this;
        if (self instanceof CreativeModeInventoryScreen) return;
        TidyUpClient.drawLocks(Minecraft.getInstance(), self, g);
    }
}
