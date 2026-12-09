package dev.lumenmc.inventory.mixin.craft;

import dev.lumenmc.inventory.craft.ShulkerCrafting;
import java.util.List;
import net.minecraft.recipebook.ServerPlaceRecipe;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.inventory.RecipeBookMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** A recipe book click: placed by this mod when shulkers, backpacks, containers or locks are involved, else by vanilla. */
@Mixin(AbstractCraftingMenu.class)
public abstract class AbstractCraftingMenuPlaceMixin {
    @SuppressWarnings({"unchecked", "rawtypes"})
    @Redirect(method = "handlePlacement", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/recipebook/ServerPlaceRecipe;placeRecipe(Lnet/minecraft/recipebook/ServerPlaceRecipe$CraftingMenuAccess;IILjava/util/List;Ljava/util/List;Lnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/item/crafting/RecipeHolder;ZZ)Lnet/minecraft/world/inventory/RecipeBookMenu$PostPlaceAction;"))
    private RecipeBookMenu.PostPlaceAction lumeninventory$place(ServerPlaceRecipe.CraftingMenuAccess access, int width, int height, List<Slot> grid,
                                                               List<Slot> toClear, Inventory inventory, RecipeHolder recipe, boolean useMax, boolean allowDropping) {
        RecipeBookMenu.PostPlaceAction done = ShulkerCrafting.place((AbstractCraftingMenu) (Object) this, inventory,
                (RecipeHolder<CraftingRecipe>) recipe, useMax, allowDropping);
        return done != null ? done : ServerPlaceRecipe.placeRecipe(access, width, height, grid, toClear, inventory, recipe, useMax, allowDropping);
    }
}
