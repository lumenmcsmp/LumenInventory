package dev.lumenmc.inventory.chest.job;

import dev.lumenmc.inventory.chest.group.GroupMode;
import dev.lumenmc.inventory.chest.group.Grouper;
import dev.lumenmc.inventory.core.ShulkerHandle;
import dev.lumenmc.inventory.core.Shulkers;
import dev.lumenmc.inventory.core.SpecialItems;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

import java.util.HashSet;
import java.util.Set;

/** Working copy of a shulker box item's 27 slots. Written back once per tick. */
public final class ShulkerBin {
    public static final int SIZE = 27;

    public final int inventorySlot;
    private final ShulkerHandle backing;
    private ItemStack shulker;
    private boolean usable = true;
    private final NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
    private final Set<String> keys = new HashSet<>();
    private final GroupMode mode;
    private boolean dirty;
    /** Everything inserted since the last write-back, so it can be handed back if the shulker vanished meanwhile. */
    private final java.util.List<ItemStack> added = new java.util.ArrayList<>();
    private boolean touched;

    public ShulkerBin(int inventorySlot, ItemStack shulker, GroupMode mode) {
        this.inventorySlot = inventorySlot;
        this.backing = null;
        this.mode = mode;
        load(shulker);
    }

    /** A bin whose shulker is found through {@code backing} instead of an inventory slot. */
    public ShulkerBin(ShulkerHandle backing, GroupMode mode) {
        this.inventorySlot = -1;
        this.backing = backing;
        this.mode = mode;
        load(backing.current());
    }

    /** True for a plain shulker box item stack (never a stack of several: they would share one contents list). */
    public static boolean isShulker(ItemStack s) {
        return Shulkers.isShulker(s);
    }

    /** True for a stack of several empty shulker boxes (only empty ones can stack). */
    public static boolean isStackedEmpty(ItemStack s) {
        return Shulkers.isStackedEmpty(s);
    }

    private void load(ItemStack stack) {
        this.shulker = stack;
        this.usable = Shulkers.usable(stack);
        for (int i = 0; i < SIZE; i++) items.set(i, ItemStack.EMPTY);
        keys.clear();
        if (!usable) return;
        ItemContainerContents contents = stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        contents.copyInto(items);
        for (ItemStack s : items) {
            if (!s.isEmpty()) keys.add(Grouper.key(s, mode));
        }
    }

    /**
     * Re-reads the shulker from the player's inventory (or its backing, e.g. a backpack; then {@code inv} is ignored). The player (or Easy Shulker Boxes) may have changed its
     * contents, moved it or dropped it since the last tick; the real stack always wins. A shulker that is gone stops
     * being used, so nothing is ever written into a stale copy.
     */
    public void refresh(net.minecraft.world.Container inv) {
        ItemStack current = backing != null ? backing.current() : inv.getItem(inventorySlot);
        load(current);
        dirty = false;
        added.clear();
    }

    /** True when the box lives inside a backpack (or another {@link ShulkerHandle}), not in an inventory slot. */
    public boolean isBacked() {
        return backing != null;
    }

    public boolean isUsable() {
        return usable;
    }

    public boolean isEmptyBin() {
        return usable && keys.isEmpty();
    }

    public boolean isFull() {
        if (!usable) return true;
        for (ItemStack s : items) {
            if (s.isEmpty() || s.getCount() < s.getMaxStackSize()) return false;
        }
        return true;
    }

    /** True if this bin is empty or only holds the given group. */
    public boolean accepts(String key) {
        return usable && keys.isEmpty() || (keys.size() == 1 && keys.contains(key)) || mode == GroupMode.MIXED;
    }

    /** Never a backpack; and a mirror must not disappear into the box that holds real compasses. */
    private boolean refuses(ItemStack stack) {
        if (SpecialItems.carriesBackpack(stack)) return true;
        if (!SpecialItems.isOwnType(stack)) return false;
        for (ItemStack s : items) {
            if (!s.isEmpty() && s.is(stack.getItem()) && !SpecialItems.isOwnType(s)) return true;
        }
        return false;
    }

    public boolean hasRoomFor(ItemStack stack) {
        if (!usable || refuses(stack)) return false;
        for (ItemStack s : items) {
            if (s.isEmpty()) return true;
            if (s.getCount() < s.getMaxStackSize() && ItemStack.isSameItemSameComponents(s, stack)) return true;
        }
        return false;
    }

    /** Inserts as much as fits; returns what is left over. Fills partial stacks first. */
    public ItemStack insert(ItemStack stack) {
        ItemStack rest = stack.copy();
        if (!usable || refuses(rest)) return rest;
        if (backing == null) fill(rest, false);
        else fillLimited(rest);
        if (rest.getCount() < stack.getCount()) { // something really went in (an earlier insert may have left dirty set)
            keys.add(Grouper.key(stack, mode));
            touched = true;
        }
        return rest;
    }

    /** {@link #fill} held to what the backing allows: all of it, else only topping up stacks already there, else nothing. */
    private void fillLimited(ItemStack rest) {
        int count = rest.getCount();
        java.util.List<ItemStack> saved = items.stream().map(ItemStack::copy).toList();
        int savedAdded = added.size();
        boolean savedDirty = dirty;
        for (boolean mergeOnly : new boolean[] {false, true}) {
            fill(rest, mergeOnly);
            if (rest.getCount() == count) return;
            ItemStack after = shulker.copy();
            after.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
            if (backing.fits(after)) return;
            for (int i = 0; i < SIZE; i++) items.set(i, saved.get(i).copy());
            while (added.size() > savedAdded) added.removeLast();
            dirty = savedDirty;
            rest.setCount(count);
        }
    }

    private void fill(ItemStack rest, boolean mergeOnly) {
        for (int i = 0; i < SIZE && !rest.isEmpty(); i++) {
            ItemStack s = items.get(i);
            if (s.isEmpty() || !ItemStack.isSameItemSameComponents(s, rest)) continue;
            int space = s.getMaxStackSize() - s.getCount();
            int move = Math.min(space, rest.getCount());
            if (move > 0) {
                added.add(rest.copyWithCount(move));
                s.grow(move);
                rest.shrink(move);
                dirty = true;
            }
        }
        for (int i = 0; !mergeOnly && i < SIZE && !rest.isEmpty(); i++) {
            if (!items.get(i).isEmpty()) continue;
            int move = Math.min(rest.getMaxStackSize(), rest.getCount());
            added.add(rest.copyWithCount(move));
            items.set(i, rest.copyWithCount(move));
            rest.shrink(move);
            dirty = true;
        }
    }

    /** True once something was put into this shulker during the run. */
    public boolean isTouched() {
        return touched;
    }

    /** How many different item types the shulker holds right now. */
    public int distinctItems() {
        return (int) items.stream().filter(s -> !s.isEmpty()).map(ItemStack::getItem).distinct().count();
    }

    public boolean isDirty() {
        return dirty;
    }

    /**
     * Writes the contents into the shulker item. If that shulker is no longer in its slot (moved, dropped, replaced),
     * nothing is written into a stale copy: what was inserted this tick goes to {@code overflow} instead, so items are
     * never lost and never duplicated.
     */
    public void writeBack(net.minecraft.world.Container inv, java.util.function.Consumer<ItemStack> overflow) {
        if (!dirty) return;
        ItemStack live = backing != null ? backing.current() : inv.getItem(inventorySlot);
        if (usable && live == shulker && isShulker(shulker)) {
            shulker.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
            if (backing != null) backing.saved();
        } else {
            for (ItemStack a : added) overflow.accept(a);
        }
        added.clear();
        dirty = false;
    }
}
