package dev.lumenmc.inventory.core.source;

import dev.lumenmc.inventory.core.Shulkers;
import dev.lumenmc.inventory.core.backpack.BackpackBridge;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.function.IntPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * The one service that knows where a player's items can come from: inventory, shulkers in the inventory, backpacks, shulkers
 * in the backpacks and containers in range.
 */
public final class ItemSources {
    private ItemSources() {}

    /**
     * The sources of the wanted types, in {@link ItemSource.Type} order. Ask once for everything you need and use that list:
     * a second call opens new backpack views, and mixing views of the same backpack loses changes.
     *
     * @param invSlots   which of the inventory slots 0..35 may be used (locks)
     * @param range      radius for CONTAINER sources
     * @param containerTypes block entity ids that count as containers
     */
    public static List<ItemSource> of(ServerPlayer player, EnumSet<ItemSource.Type> wanted, IntPredicate invSlots,
                                      int range, List<String> containerTypes) {
        List<ItemSource> out = new ArrayList<>();
        if (wanted.contains(ItemSource.Type.INVENTORY)) out.add(inventory(player.getInventory(), invSlots));
        if (wanted.contains(ItemSource.Type.INVENTORY_SHULKER)) out.addAll(inventoryShulkers(player.getInventory(), invSlots));
        out.addAll(BackpackBridge.sources(player, wanted.contains(ItemSource.Type.BACKPACK), wanted.contains(ItemSource.Type.BACKPACK_SHULKER)));
        if (wanted.contains(ItemSource.Type.CONTAINER)) {
            for (NearbyContainers.Found f : NearbyContainers.find(player, range, containerTypes)) out.add(container(f));
        }
        return out;
    }

    /** The main inventory and hotbar; slots the predicate refuses read as empty. */
    public static ItemSource inventory(Inventory inv, IntPredicate slots) {
        return new ItemSource() {
            @Override public Type type() { return Type.INVENTORY; }
            @Override public int size() { return 36; }
            @Override public ItemStack get(int slot) { return slots.test(slot) ? inv.getItem(slot) : ItemStack.EMPTY; }
            @Override public void save() { inv.setChanged(); }
            @Override public ItemStack extract(int slot, int count) {
                ItemStack out = get(slot).split(count);
                if (!out.isEmpty()) inv.setChanged();
                return out;
            }
        };
    }

    /** One source per usable shulker box in the allowed inventory slots. */
    public static List<ItemSource> inventoryShulkers(Inventory inv, IntPredicate slots) {
        List<ItemSource> out = new ArrayList<>();
        for (int i = 0; i < 36; i++) {
            ItemStack box = inv.getItem(i);
            if (!slots.test(i) || !Shulkers.usable(box)) continue;
            out.add(new ItemSource() {
                @Override public Type type() { return Type.INVENTORY_SHULKER; }
                @Override public int size() { return Shulkers.SLOTS; }
                @Override public ItemStack get(int slot) { return Shulkers.read(box).get(slot); }
                @Override public ItemStack extract(int slot, int count) {
                    NonNullList<ItemStack> items = Shulkers.read(box);
                    ItemStack got = items.get(slot).split(count);
                    if (!got.isEmpty()) {
                        Shulkers.write(box, items);
                        inv.setChanged();
                    }
                    return got;
                }
            });
        }
        return out;
    }

    private static ItemSource container(NearbyContainers.Found f) {
        return new ItemSource() {
            @Override public Type type() { return Type.CONTAINER; }
            @Override public BlockPos pos() { return f.pos(); }
            @Override public int size() { return f.container().getContainerSize(); }
            @Override public ItemStack get(int slot) { return f.container().getItem(slot); }
            @Override public ItemStack extract(int slot, int count) {
                ItemStack got = f.container().removeItem(slot, count);
                if (!got.isEmpty()) f.container().setChanged();
                return got;
            }
        };
    }
}
