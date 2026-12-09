package dev.lumenmc.inventory.restock;

import dev.lumenmc.inventory.core.Kind;
import dev.lumenmc.inventory.core.SpecialItems;
import dev.lumenmc.inventory.core.backpack.BackpackBridge;
import dev.lumenmc.inventory.core.source.ItemSource;
import dev.lumenmc.inventory.core.source.ItemSources;
import dev.lumenmc.inventory.mixin.ItemEntityAccessor;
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
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Refills a hotbar slot (and optionally the off hand) when what was in it is used up or runs low, from the inventory, the
 * shulker boxes in it, the backpacks and the shulker boxes in those. Taking out of shulker boxes is the one explicit
 * exception to "this mod never empties a shulker". Locked slots are neither refilled nor taken from.
 *
 * <p>Works by comparing the watched slots with the previous tick, only with no other window open and nothing on the cursor.
 */
public final class AutoRestock {
    private static final int OFFHAND = 9;

    private record Watched(ItemStack[] stacks, int[] totals, int loan) {}

    private record Pending(int slot, ItemStack like, RestockRules.Event event) {}

    private static final Map<UUID, Watched> STATE = new HashMap<>();

    private AutoRestock() {}

    public static void tick(MinecraftServer server) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) tickPlayer(p);
    }

    public static void tickPlayer(ServerPlayer p) {
        RestockSettings settings = RestockModule.effective(p);
        if (!settings.enabled || !p.isAlive() || p.isSpectator() || p.isCreative()) {
            STATE.remove(p.getUUID());
            return;
        }
        Watched before = STATE.get(p.getUUID());
        if (before != null && p.containerMenu == p.inventoryMenu && p.inventoryMenu.getCarried().isEmpty()) {
            try {
                for (Pending pending : changes(p, settings, before)) restock(p, settings, pending);
            } catch (RuntimeException e) {
                dev.lumenmc.inventory.LumenInventory.LOGGER.error("Restock failed", e);
            }
        }
        STATE.put(p.getUUID(), watch(p));
    }

    public static void forget(UUID id) {
        STATE.remove(id);
    }

    private static int inventorySlot(int watched) {
        return watched == OFFHAND ? Inventory.SLOT_OFFHAND : watched;
    }

    private static Watched watch(ServerPlayer p) {
        ItemStack[] stacks = new ItemStack[10];
        int[] totals = new int[10];
        for (int i = 0; i < 10; i++) {
            stacks[i] = p.getInventory().getItem(inventorySlot(i)).copy();
            if (!stacks[i].isEmpty()) totals[i] = total(p, stacks[i]);
        }
        return new Watched(stacks, totals, BackpackBridge.loanSlot(p));
    }

    /** Everything of this item the player holds: inventory, armor, off hand, 2x2 grid and cursor (not the crafting preview). */
    private static int total(ServerPlayer p, ItemStack like) {
        int n = p.inventoryMenu.getCarried().is(like.getItem()) ? p.inventoryMenu.getCarried().getCount() : 0;
        List<Slot> slots = p.inventoryMenu.slots;
        for (int i = 1; i < slots.size(); i++) {
            ItemStack s = slots.get(i).getItem();
            if (s.is(like.getItem())) n += s.getCount();
        }
        return n;
    }

    private static List<Pending> changes(ServerPlayer p, RestockSettings settings, Watched before) {
        List<Pending> out = new ArrayList<>();
        long locks = LockMasks.get(p.getUUID());
        int loan = BackpackBridge.loanSlot(p);
        for (int i = 0; i < 10; i++) {
            if (i == OFFHAND && !settings.offhand) continue;
            int slot = inventorySlot(i);
            ItemStack old = before.stacks()[i];
            // a borrowed tool going back to its backpack is not "used up"
            if (old.isEmpty() || SlotScope.isLocked(locks, slot) || slot == before.loan() || slot == loan) continue;
            ItemStack now = p.getInventory().getItem(slot);
            boolean same = ItemStack.isSameItemSameComponents(now, old);
            if (same && now.getCount() >= old.getCount()) continue;
            RestockRules.Event event = RestockRules.event(old.getCount(), now.getCount(), same, isRemainder(old, now),
                    before.totals()[i], total(p, old), settings.threshold);
            if (event == RestockRules.Event.NONE || !wanted(settings, old) || droppedJustNow(p, old)) continue;
            out.add(new Pending(slot, old, event));
        }
        return out;
    }

    /**
     * Whether the settings let this item be restocked at all. Backpacks, mirrors and power items never are, and neither are
     * totems: the backpack's totem power already fills the off hand, so a refill would leave the player with two out.
     */
    static boolean wanted(RestockSettings s, ItemStack stack) {
        if (stack.is(Items.TOTEM_OF_UNDYING) || stack.has(DataComponents.DEATH_PROTECTION)) return false;
        if (SpecialItems.isOwnType(stack) || SpecialItems.carriesBackpack(stack)) return false;
        if (excluded(s.excludedItems, stack)) return false;
        if (stack.isDamageableItem()) return s.tools;
        if (stack.has(DataComponents.POTION_CONTENTS)) return s.potions;
        if (stack.has(DataComponents.FOOD)) return s.food;
        if (stack.getItem() instanceof BlockItem) return s.blocks;
        return s.other;
    }

    public static boolean excluded(List<String> entries, ItemStack stack) {
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        for (String entry : entries) {
            if (entry.startsWith("#")) {
                Identifier tag = Identifier.tryParse(entry.substring(1));
                if (tag != null && stack.is(TagKey.create(Registries.ITEM, tag))) return true;
            } else if (entry.equals(id) || ("minecraft:" + entry).equals(id)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isRemainder(ItemStack old, ItemStack now) {
        if (now.isEmpty() || ItemStack.isSameItem(old, now)) return false;
        // only what is eaten or drunk: an emptied water bucket stays in hand, to scoop the water back up
        var use = old.get(DataComponents.USE_REMAINDER);
        return use != null && now.is(use.convertInto().item().value());
    }

    private static boolean droppedJustNow(ServerPlayer p, ItemStack like) {
        return !p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(4), e -> {
            var thrower = ((ItemEntityAccessor) e).lumeninventory$thrower();
            return e.tickCount <= 3 && ItemStack.isSameItem(e.getItem(), like) && thrower != null && thrower.getUUID().equals(p.getUUID());
        }).isEmpty();
    }

    private static void restock(ServerPlayer p, RestockSettings settings, Pending pending) {
        BackpackBridge.restoreHand(p);
        Inventory inv = p.getInventory();
        int slot = pending.slot();
        ItemStack like = pending.like();
        ItemStack now = inv.getItem(slot);
        boolean stillThere = switch (pending.event()) {
            case USED_UP -> now.isEmpty();
            case REMAINDER -> isRemainder(like, now);
            default -> ItemStack.isSameItemSameComponents(now, like);
        };
        if (!stillThere) return;
        // tools match by type (their damage differs); everything else must be identical
        Kind kind = Kind.of(like);
        Predicate<ItemStack> match = like.isDamageableItem()
                ? s -> Kind.of(s).equals(kind)
                : s -> ItemStack.isSameItemSameComponents(s, like);

        long locks = LockMasks.get(p.getUUID());
        List<ItemSource> sources = sources(p, settings, locks, slot);
        List<Refill.Stash<ItemStack>> stashes = new ArrayList<>();
        boolean any = false;
        for (ItemSource source : sources) {
            // from the plain inventory only the rows above the hotbar are used
            int from = source.type() == ItemSource.Type.INVENTORY ? 9 : 0;
            for (int i = from; i < source.size() && !any; i++) any = !source.get(i).isEmpty() && match.test(source.get(i));
            stashes.add(max -> take(source, from, match, max));
        }
        if (!any) return;
        // the empty bottle or bowl moves out of the way first; with no room for it the slot is left as it is
        if (pending.event() == RestockRules.Event.REMAINDER && !moveAway(inv, slot, locks)) return;

        Slot target = p.inventoryMenu.getSlot(slot == Inventory.SLOT_OFFHAND ? 45 : 36 + slot);
        int cap = Math.min(target.getMaxStackSize(like), like.getMaxStackSize());
        Refill.topUp(target.getItem().getCount(), cap, ItemStack::getCount, stashes, piece -> {
            ItemStack in = target.getItem();
            if (in.isEmpty()) target.set(piece);
            else in.grow(piece.getCount());
        });
        target.setChanged();
    }

    /** All the sources asked for in one go (see {@link ItemSources#of}), in the player's order. */
    private static List<ItemSource> sources(ServerPlayer p, RestockSettings settings, long locks, int targetSlot) {
        EnumSet<ItemSource.Type> types = EnumSet.noneOf(ItemSource.Type.class);
        for (String s : settings.sources) types.add(RestockSettings.type(s));
        if (types.isEmpty()) return List.of();
        List<ItemSource> all = ItemSources.of(p, types, i -> i != targetSlot && !SlotScope.isLocked(locks, i), 0, List.of());
        List<ItemSource> out = new ArrayList<>();
        for (String s : settings.sources) {
            ItemSource.Type type = RestockSettings.type(s);
            for (ItemSource source : all) if (source.type() == type) out.add(source);
        }
        return out;
    }

    private static List<ItemStack> take(ItemSource source, int from, Predicate<ItemStack> match, int max) {
        List<ItemStack> out = new ArrayList<>();
        for (int i = from; i < source.size() && max > 0; i++) {
            if (source.get(i).isEmpty() || !match.test(source.get(i))) continue;
            // a piece must be the same as what is already going into the slot, or growing it would change items
            if (!out.isEmpty() && !ItemStack.isSameItemSameComponents(source.get(i), out.get(0))) continue;
            ItemStack got = source.extract(i, max);
            if (got.isEmpty()) continue;
            max -= got.getCount();
            out.add(got);
        }
        return out;
    }

    /** Moves the whole stack of {@code slot} to another unlocked slot (rows first). False, and nothing moved, if it does not fit. */
    private static boolean moveAway(Inventory inv, int slot, long locks) {
        ItemStack stack = inv.getItem(slot);
        for (boolean merge : new boolean[] {true, false}) {
            for (int n = 0; n < 36; n++) {
                int i = (n + 9) % 36;
                if (i == slot || SlotScope.isLocked(locks, i)) continue;
                ItemStack in = inv.getItem(i);
                if (merge && ItemStack.isSameItemSameComponents(in, stack) && in.getCount() + stack.getCount() <= in.getMaxStackSize()) {
                    in.grow(stack.getCount());
                } else if (!merge && in.isEmpty()) {
                    inv.setItem(i, stack.copy());
                } else {
                    continue;
                }
                inv.setItem(slot, ItemStack.EMPTY);
                inv.setChanged();
                return true;
            }
        }
        return false;
    }
}
