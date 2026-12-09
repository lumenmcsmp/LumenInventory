package dev.lumenmc.inventory.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Window position/size (moves with the recipe book) and the slot under the cursor. Shared by every module. */
@Mixin(AbstractContainerScreen.class)
public interface AbstractContainerScreenAccessor {
    @Accessor("leftPos") int lumeninventory$leftPos();
    @Accessor("topPos") int lumeninventory$topPos();
    @Accessor("imageWidth") int lumeninventory$imageWidth();
    @Accessor("imageHeight") int lumeninventory$imageHeight();
    @Accessor("hoveredSlot") Slot lumeninventory$hoveredSlot();
}
