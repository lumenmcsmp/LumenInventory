package dev.lumenmc.inventory.tidyup.server;

import dev.lumenmc.inventory.core.Kind;
import dev.lumenmc.inventory.core.source.ItemSource;
import dev.lumenmc.inventory.core.source.ItemSources;
import dev.lumenmc.inventory.tidyup.logic.Refill;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Tops up one slot from the player's backpacks and the shulkers inside them. */
public final class BackpackRefill {
    private BackpackRefill() {}

    /**
     * Tops up {@code slot} (or, when it is empty, refills it with the type of {@code like}). Returns how many items moved.
     */
    public static int refill(ServerPlayer player, Slot slot, ItemStack like, boolean allowShulkers) {
        ItemStack cur = slot.getItem();
        ItemStack ref = cur.isEmpty() ? like : cur;
        if (ref.isEmpty()) return 0;
        int cap = Math.min(slot.getMaxStackSize(ref), ref.getMaxStackSize());
        if (cur.getCount() >= cap || !slot.mayPlace(ref)) return 0;
        // tools match by type (their damage differs); everything else must be identical
        Kind kind = Kind.of(ref);
        Predicate<ItemStack> match = ref.isDamageableItem()
                ? s -> Kind.of(s).equals(kind)
                : s -> ItemStack.isSameItemSameComponents(s, ref);
        EnumSet<ItemSource.Type> types = EnumSet.of(ItemSource.Type.BACKPACK);
        if (allowShulkers) types.add(ItemSource.Type.BACKPACK_SHULKER);
        List<Refill.Stash<ItemStack>> stashes = new ArrayList<>();
        for (ItemSource source : ItemSources.of(player, types, i -> false, 0, List.of())) stashes.add(max -> source.take(match, max));
        int moved = Refill.topUp(cur.getCount(), cap, ItemStack::getCount, stashes, piece -> {
            ItemStack now = slot.getItem();
            if (now.isEmpty()) slot.set(piece);
            else now.grow(piece.getCount());
        });
        if (moved > 0) slot.setChanged();
        return moved;
    }
}
