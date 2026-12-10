package dev.lumenmc.inventory.shulkerpick;

import dev.lumenmc.inventory.core.SpecialItems;
import dev.lumenmc.inventory.core.backpack.BackpackBridge;
import dev.lumenmc.inventory.core.source.ItemSource;
import dev.lumenmc.inventory.core.source.ItemSources;
import dev.lumenmc.inventory.restock.AutoRestock;
import dev.lumenmc.inventory.stash.Lang;
import dev.lumenmc.inventory.tidyup.logic.Refill;
import dev.lumenmc.inventory.tidyup.logic.SlotScope;
import dev.lumenmc.inventory.tidyup.server.LockMasks;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Brings an item from the shulker boxes in the inventory and in the backpack to a hotbar slot, for Litematica's Easy Place and
 * Pick Block when no loose copy is left. Only ever takes what the slot can hold (one stack); the boxes keep the rest.
 */
public final class ShulkerPick {
    public static final String NONE = "lumeninventory.shulkerpick.none";
    public static final String NO_ROOM = "lumeninventory.shulkerpick.no_room";
    public static final String LOCKED = "lumeninventory.shulkerpick.locked";

    /** Why nothing happened (or that it did), for tests and messages. */
    public enum Result { DONE, DISABLED, TOO_SOON, REFUSED, LOCKED, NOT_FOUND, NO_ROOM }

    private static final Map<UUID, Long> LAST = new HashMap<>();
    private static final Map<UUID, Long> LAST_MESSAGE = new HashMap<>();

    private ShulkerPick() {}

    public static void forget(UUID id) {
        LAST.remove(id);
        LAST_MESSAGE.remove(id);
    }

    public static Result handle(ServerPlayer p, int hotbar, ItemStack want) {
        ShulkerPickSettings settings = ShulkerPickModule.SERVER.get();
        if (!settings.enabled) return Result.DISABLED;
        long now = p.level().getGameTime();
        Long last = LAST.get(p.getUUID());
        if (last != null && now - last < settings.cooldownTicks) return Result.TOO_SOON;
        LAST.put(p.getUUID(), now);

        Inventory inv = p.getInventory();
        // only a plain inventory window with an empty cursor: nothing may be in the middle of being moved
        if (hotbar < 0 || hotbar > 8 || want.isEmpty() || !p.isAlive() || p.isSpectator() || p.containerMenu != p.inventoryMenu
                || !p.inventoryMenu.getCarried().isEmpty() || SpecialItems.isOwnType(want) || SpecialItems.carriesBackpack(want)) {
            return Result.REFUSED;
        }
        long locks = LockMasks.get(p.getUUID());
        if (SlotScope.isLocked(locks, hotbar)) {
            tell(p, LOCKED, now);
            return Result.LOCKED;
        }
        BackpackBridge.restoreHand(p);
        if (hotbar == BackpackBridge.loanSlot(p)) return Result.REFUSED;

        ItemStack like = want.copyWithCount(1);
        Predicate<ItemStack> match = s -> ItemStack.isSameItemSameComponents(s, like);
        ItemStack there = inv.getItem(hotbar);
        boolean sameThere = !there.isEmpty() && match.test(there);
        if (sameThere && there.getCount() >= there.getMaxStackSize()) return Result.DONE; // already full

        // Everything is read once (a second look would open new backpack views). The target slot is never a source.
        EnumSet<ItemSource.Type> types = EnumSet.noneOf(ItemSource.Type.class);
        for (String s : settings.sources) {
            switch (s) {
                case "inventory_shulkers" -> types.add(ItemSource.Type.INVENTORY_SHULKER);
                case "backpack" -> types.add(ItemSource.Type.BACKPACK);
                case "backpack_shulkers" -> types.add(ItemSource.Type.BACKPACK_SHULKER);
                default -> { }
            }
        }
        if (types.isEmpty()) return Result.DISABLED;
        List<ItemSource> all = ItemSources.of(p, types, i -> i != hotbar && !SlotScope.isLocked(locks, i), 0, List.of());
        List<ItemSource> ordered = new ArrayList<>();
        for (String s : settings.sources) {
            ItemSource.Type type = switch (s) {
                case "inventory_shulkers" -> ItemSource.Type.INVENTORY_SHULKER;
                case "backpack" -> ItemSource.Type.BACKPACK;
                default -> ItemSource.Type.BACKPACK_SHULKER;
            };
            for (ItemSource source : all) if (source.type() == type) ordered.add(source);
        }
        boolean any = false;
        for (ItemSource source : ordered) {
            for (int i = 0; i < source.size() && !any; i++) any = !source.get(i).isEmpty() && match.test(source.get(i));
        }
        if (!any) {
            tell(p, NONE, now, Component.translatable(like.getItem().getDescriptionId()).getString());
            return Result.NOT_FOUND;
        }
        // whatever else sits in the slot goes to the inventory; with no room for it nothing moves
        if (!there.isEmpty() && !sameThere && !AutoRestock.moveAway(inv, hotbar, locks)) {
            tell(p, NO_ROOM, now, hotbar + 1);
            return Result.NO_ROOM;
        }

        List<Refill.Stash<ItemStack>> stashes = new ArrayList<>();
        for (ItemSource source : ordered) stashes.add(max -> take(source, match, max));
        Slot target = p.inventoryMenu.getSlot(36 + hotbar);
        int cap = Math.min(target.getMaxStackSize(like), like.getMaxStackSize());
        Refill.topUp(target.getItem().getCount(), cap, ItemStack::getCount, stashes, piece -> {
            ItemStack in = target.getItem();
            if (in.isEmpty()) target.set(piece);
            else in.grow(piece.getCount());
        });
        target.setChanged();
        return Result.DONE;
    }

    private static List<ItemStack> take(ItemSource source, Predicate<ItemStack> match, int max) {
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < source.size() && max > 0; i++) {
            if (source.get(i).isEmpty() || !match.test(source.get(i))) continue;
            ItemStack got = source.extract(i, max);
            if (got.isEmpty()) continue;
            max -= got.getCount();
            out.add(got);
        }
        return out;
    }

    /** An action bar line, at most one every 2 seconds per player so holding the key does not spam. */
    private static void tell(ServerPlayer p, String key, long now, Object... args) {
        Long last = LAST_MESSAGE.get(p.getUUID());
        if (last != null && now - last < 40) return;
        LAST_MESSAGE.put(p.getUUID(), now);
        p.sendSystemMessage(Lang.text(p.clientInformation().language(), key, args), true);
    }
}
