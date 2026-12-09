package dev.lumenmc.inventory.tidyup.server;

import dev.lumenmc.inventory.core.backpack.BackpackBridge;
import dev.lumenmc.inventory.core.Shulkers;
import dev.lumenmc.inventory.tidyup.logic.StackOrder;
import dev.lumenmc.inventory.tidyup.logic.SortOrder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.ToIntFunction;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Shulker-aware steps. Items only ever go INTO shulkers, never out: a shulker is never emptied by a sort or a
 * move. Everything runs inside the op's snapshot/rollback.
 */
final class ShulkerPass {
    private ShulkerPass() {}

    /**
     * Loose items of {@code from} go into the shulkers of {@code holders}: first those that already hold the item,
     * then (if {@code allowEmpty}) completely empty ones. Whatever does not fit stays where it was.
     */
    static int fill(ServerPlayer player, List<Slot> from, List<Slot> holders, boolean excludeUniform, boolean allowEmpty, boolean fillOnly) {
        List<Slot> boxes = shulkers(player, holders, excludeUniform);
        if (boxes.isEmpty()) return 0;
        int moved = 0;
        for (Slot src : from) {
            ItemStack st = src.getItem();
            if (st.isEmpty() || Shulkers.isShulker(st) || !src.mayPickup(player) || !st.getItem().canFitInsideContainerItems()
                    || dev.lumenmc.inventory.core.SpecialItems.carriesBackpack(st)) continue;
            ItemStack rest = st.copy();
            // 1) shulkers that already hold this item
            for (Slot sh : boxes) {
                if (rest.isEmpty()) break;
                NonNullList<ItemStack> inner = Shulkers.read(sh.getItem());
                if (inner.stream().noneMatch(s -> ItemStack.isSameItemSameComponents(s, rest))) continue;
                moved += put(src, sh, inner, rest, fillOnly);
            }
            // 2) an empty shulker
            if (allowEmpty && !fillOnly) {
                for (Slot sh : boxes) {
                    if (rest.isEmpty()) break;
                    NonNullList<ItemStack> inner = Shulkers.read(sh.getItem());
                    if (inner.stream().anyMatch(s -> !s.isEmpty())) continue;
                    moved += put(src, sh, inner, rest, false);
                }
            }
            if (rest.getCount() != st.getCount()) src.set(rest.isEmpty() ? ItemStack.EMPTY : rest);
        }
        return moved;
    }

    /**
     * Opt-in: takes items out of the shulkers in {@code boxes} (the container side) into {@code dst}, with the same
     * rules as a loose stack: {@code fillOnly} tops up partial stacks only, {@code matchOnly} needs the item type to
     * be in {@code dst} already. Only what fits leaves the shulker; the boxes themselves never move.
     */
    static int unload(ServerPlayer player, List<Slot> boxes, List<Slot> dst, boolean fillOnly, boolean matchOnly, boolean excludeUniform) {
        int moved = 0;
        for (Slot sh : shulkers(player, boxes, excludeUniform)) {
            NonNullList<ItemStack> inner = Shulkers.read(sh.getItem());
            int before = moved;
            for (int i = 0; i < inner.size(); i++) {
                ItemStack st = inner.get(i);
                if (st.isEmpty() || (matchOnly && !SortService.containsType(dst, st))) continue;
                int had = st.getCount();
                ItemStack rest = st.copy();
                SortService.topUp(rest, dst);
                if (!fillOnly) SortService.fillEmpty(rest, dst);
                if (rest.getCount() == had) continue;
                moved += had - rest.getCount();
                inner.set(i, rest.isEmpty() ? ItemStack.EMPTY : rest);
            }
            if (moved != before) {
                Shulkers.write(sh.getItem(), inner);
                sh.setChanged();
            }
        }
        return moved;
    }

    /**
     * Inserts into the box in {@code sh}. A box inside a backpack that receives items from outside it is held to the backpack's size
     * cap: if the whole insert does not fit, only topping up the stacks already there is tried. Moves within one backpack add nothing.
     */
    private static int put(Slot src, Slot sh, NonNullList<ItemStack> inner, ItemStack rest, boolean fillOnly) {
        ItemStack left = rest.copy();
        insert(inner, left, fillOnly);
        int n = rest.getCount() - left.getCount();
        if (n <= 0) return 0;
        if (!BackpackBridge.isStorage(src)) {
            ItemStack after = sh.getItem().copy();
            Shulkers.write(after, inner);
            if (!BackpackBridge.fitsSize(sh, after))
                return fillOnly ? 0 : put(src, sh, Shulkers.read(sh.getItem()), rest, true);
        }
        rest.setCount(left.getCount());
        Shulkers.write(sh.getItem(), inner);
        sh.setChanged();
        return n;
    }

    /** Sorts what each shulker holds (merging partial stacks). Nothing leaves the shulker. */
    static void sortInside(ServerPlayer player, List<Slot> slots, SortOrder order, List<String> start, List<String> end, List<String> rules) {
        for (Slot sh : slots) {
            ItemStack box = sh.getItem();
            if (!Shulkers.isShulker(box) || !sh.mayPickup(player)) continue;
            NonNullList<ItemStack> inner = Shulkers.read(box);
            List<ItemStack> pool = new ArrayList<>();
            for (ItemStack s : inner) if (!s.isEmpty()) pool.add(s.copy());
            if (pool.size() < 2) continue;
            List<ItemStack> merged = StackOrder.merge(pool);
            merged.sort(StackOrder.comparator(order, it -> ItemRanks.creative(player, it), merged, start, end, rules));
            if (merged.size() > Shulkers.SLOTS) continue;
            NonNullList<ItemStack> out = NonNullList.withSize(Shulkers.SLOTS, ItemStack.EMPTY);
            for (int i = 0; i < merged.size(); i++) out.set(i, merged.get(i));
            Shulkers.write(box, out);
            sh.setChanged();
        }
    }

    /** Shulker order key: the creative rank of the item it holds most of; empty boxes go last. */
    static ToIntFunction<ItemStack> contentKey(ServerPlayer player) {
        return box -> {
            Item best = null;
            long bestCount = 0;
            java.util.Map<Item, Long> totals = new java.util.HashMap<>();
            for (ItemStack s : Shulkers.read(box)) {
                if (s.isEmpty()) continue;
                long c = totals.merge(s.getItem(), (long) s.getCount(), Long::sum);
                if (c > bestCount) { bestCount = c; best = s.getItem(); }
            }
            return best == null ? Integer.MAX_VALUE : ItemRanks.creative(player, best);
        };
    }

    /** Boxes grouped by what they hold (same item together), empties after the filled ones. */
    static Comparator<ItemStack> boxOrder(ServerPlayer player, Comparator<ItemStack> fallback) {
        ToIntFunction<ItemStack> key = contentKey(player);
        return Comparator.<ItemStack>comparingInt(key).thenComparing(fallback);
    }

    private static List<Slot> shulkers(ServerPlayer player, List<Slot> slots, boolean excludeUniform) {
        List<Slot> out = new ArrayList<>();
        for (Slot s : slots) {
            ItemStack st = s.getItem();
            if (!Shulkers.isShulker(st) || !s.mayPickup(player)) continue;
            if (excludeUniform && Shulkers.isUniformFull(st)) continue;
            out.add(s);
        }
        return out;
    }

    /** Partial stacks first, then empty slots (not for stack fill); whatever does not fit stays in {@code rest}. */
    private static void insert(NonNullList<ItemStack> inner, ItemStack rest, boolean fillOnly) {
        for (ItemStack t : inner) {
            if (rest.isEmpty()) return;
            if (t.isEmpty() || !ItemStack.isSameItemSameComponents(t, rest)) continue;
            int n = Math.min(t.getMaxStackSize() - t.getCount(), rest.getCount());
            if (n <= 0) continue;
            t.grow(n);
            rest.shrink(n);
        }
        if (fillOnly) return;
        for (int i = 0; i < inner.size() && !rest.isEmpty(); i++) {
            if (!inner.get(i).isEmpty()) continue;
            int n = Math.min(rest.getCount(), rest.getMaxStackSize());
            inner.set(i, rest.copyWithCount(n));
            rest.shrink(n);
        }
    }
}
