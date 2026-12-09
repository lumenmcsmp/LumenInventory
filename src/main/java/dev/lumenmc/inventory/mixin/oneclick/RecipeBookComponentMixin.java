package dev.lumenmc.inventory.mixin.oneclick;

import dev.lumenmc.inventory.oneclick.client.OneClickCraftingMod;
import dev.lumenmc.inventory.oneclick.config.OneClickCraftingConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RecipeBookComponent.class)
public abstract class RecipeBookComponentMixin {

   // Vanilla recipe book panel size (RecipeBookComponent draws a 147x166 panel).
   private static final int PANEL_W = 147;
   private static final int PANEL_H = 166;

   @Shadow
   private void updateStackedContents() {
   }

   private boolean occ$mouseInBook() {
      Minecraft mc = Minecraft.getInstance();
      RecipeBookComponentAccessor acc = (RecipeBookComponentAccessor) this;
      double x = mc.mouseHandler.getScaledXPos(mc.getWindow());
      double y = mc.mouseHandler.getScaledYPos(mc.getWindow());
      int left = acc.callGetXOrigin();
      int top = acc.callGetYOrigin();
      return x >= left && x < left + PANEL_W && y >= top && y < top + PANEL_H;
   }

   // The inventory changed (a craft happened): vanilla re-filters and reorders the book.
   // While a freeze is active, hold that back; tick() replays it once the freeze ends.
   @Inject(method = "updateStackedContents()V", at = @At("HEAD"), cancellable = true)
   private void occ$deferRefresh(CallbackInfo ci) {
      OneClickCraftingMod mod = OneClickCraftingMod.getInstance();
      OneClickCraftingConfig cfg = OneClickCraftingConfig.getInstance();
      if (mod == null || !cfg.freezeActive()) return;
      if (mod.freeze.shouldDefer(System.currentTimeMillis(), occ$mouseInBook(), cfg.getFreezeTimeoutMs())) {
         mod.freeze.markPending();
         ci.cancel();
      }
   }

   @Inject(method = "tick()V", at = @At("HEAD"))
   private void occ$replayRefresh(CallbackInfo ci) {
      OneClickCraftingMod mod = OneClickCraftingMod.getInstance();
      OneClickCraftingConfig cfg = OneClickCraftingConfig.getInstance();
      if (mod == null) return;
      if (mod.freeze.consumePending(System.currentTimeMillis(), occ$mouseInBook(), cfg.getFreezeTimeoutMs())) {
         updateStackedContents();
      }
   }

   @Redirect(
      method = "keyPressed(Lnet/minecraft/client/input/KeyEvent;)Z",
      at = @At(value = "INVOKE",
         target = "Lnet/minecraft/client/input/KeyEvent;isSelection()Z")
   )
   private boolean overrideIsSelection(KeyEvent event) {
      OneClickCraftingMod mod = OneClickCraftingMod.getInstance();
      if (event.isSelection() && mod != null && mod.input.repeatLast.matches(event.key())) {
         return false;
      }
      return event.isSelection();
   }
}
