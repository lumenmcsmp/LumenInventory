package dev.lumenmc.inventory.mixin.craft;

import dev.lumenmc.inventory.craft.client.CraftClient;
import net.minecraft.world.entity.player.StackedItemContents;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Client: the recipe book also counts what the server said it can take from shulkers, so those recipes light up. */
@Mixin(AbstractCraftingMenu.class)
public abstract class RecipeBookExtrasMixin {
    @Inject(method = "fillCraftSlotsStackedContents", at = @At("TAIL"))
    private void lumeninventory$extras(StackedItemContents contents, CallbackInfo ci) {
        CraftClient.account(((AbstractContainerMenu) (Object) this).containerId, contents);
    }
}
