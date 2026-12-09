package dev.lumenmc.inventory.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Who threw an item on the ground, even when that entity cannot be looked up. */
@Mixin(ItemEntity.class)
public interface ItemEntityAccessor {
    @Accessor("thrower")
    EntityReference<Entity> lumeninventory$thrower();
}
