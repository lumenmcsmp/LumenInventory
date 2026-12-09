package dev.lumenmc.inventory.mixin;

import dev.lumenmc.inventory.tidyup.client.ClientConfig;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Hides Traveler's Backpack's own sort/quick-stack/transfer buttons while LumenTidyUp replaces them.
 * Pseudo: does nothing (and does not fail) when the mod is not installed or the class changed.
 */
@Pseudo
@Mixin(targets = "com.tiviacz.travelersbackpack.client.screens.widgets.SortingButtons")
public class BackpackSortingButtonsMixin {
    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true, require = 0)
    private void lumeninventory$hideRender(GuiGraphicsExtractor g, int mx, int my, float dt, CallbackInfo ci) {
        if (ClientConfig.get().replaceBackpackSort) ci.cancel();
    }

    @Inject(method = "renderTooltip", at = @At("HEAD"), cancellable = true, require = 0)
    private void lumeninventory$hideTooltip(GuiGraphicsExtractor g, int mx, int my, CallbackInfo ci) {
        if (ClientConfig.get().replaceBackpackSort) ci.cancel();
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true, require = 0)
    private void lumeninventory$ignoreClick(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        if (ClientConfig.get().replaceBackpackSort) cir.setReturnValue(false);
    }
}
