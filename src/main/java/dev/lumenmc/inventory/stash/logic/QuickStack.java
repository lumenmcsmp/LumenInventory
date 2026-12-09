package dev.lumenmc.inventory.stash.logic;

import dev.lumenmc.inventory.core.Kind;
import dev.lumenmc.inventory.core.Shulkers;
import dev.lumenmc.inventory.core.SpecialItems;
import dev.lumenmc.inventory.core.source.ItemSource;
import dev.lumenmc.inventory.core.source.NearbyContainers;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.entity.HopperBlockEntity;

/**
 * One quick stack pass, inside one tick. What the player's sources hold goes to the containers it belongs to, and stays in
 * shulker boxes there whenever it can:
 * <ol>
 *   <li>a shulker box of the player holding ONE item first completes the boxes of that item in the container and then moves
 *       whole; if it ends up empty the player keeps it;</li>
 *   <li>everything else (loose stacks and what mixed boxes hold) completes the boxes holding that item, then fills empty
 *       boxes already in the container, and only then goes in loose.</li>
 * </ol>
 * An item belongs to a container that already holds it, unless it is assigned: then only to its assigned containers.
 * Nothing is created or destroyed: every step puts into the destination and removes the same amount from the origin.
 */
public final class QuickStack {
    /**
     * @param shulkers          use the shulker boxes in the containers
     * @param fillEmpty         ...the empty ones too
     * @param inventoryShulkers also take from the shulker boxes in the inventory (backpack ones always count)
     * @param assigned          null for an unassigned item; otherwise the positions it may go to (maybe none in range)
     */
    public record Options(boolean shulkers, boolean fillEmpty, boolean inventoryShulkers,
                          Function<Item, Set<BlockPos>> assigned) {}

    /** @param heldBack assigned items that stayed with the player because their containers were full or out of reach */
    public record Outcome(int moved, Set<BlockPos> touched, Set<Kind> movedTypes, Map<Item, Integer> heldBack) {}

    private final Options opt;
    private final List<Dest> dests = new ArrayList<>();
    private final Set<BlockPos> touched = new LinkedHashSet<>();
    private final Set<Kind> movedTypes = new HashSet<>();
    private final Map<Item, Integer> heldBack = new LinkedHashMap<>();
    private int moved;

    private QuickStack(Options opt) {
        this.opt = opt;
    }

    /** The containers that take part, as they were before anything moved. */
    private final class Dest {
        final BlockPos pos;
        final Container c;
        final Set<Kind> loose = new HashSet<>();
        final List<ItemStack> boxed = new ArrayList<>();

        Dest(NearbyContainers.Found f) {
            pos = f.pos();
            c = f.container();
            for (int i = 0; i < c.getContainerSize(); i++) {
                ItemStack s = c.getItem(i);
                if (s.isEmpty()) continue;
                loose.add(Kind.of(s));
                if (opt.shulkers && Shulkers.usable(s)) for (ItemStack in : Shulkers.read(s)) if (!in.isEmpty()) boxed.add(in);
            }
        }

        boolean holds(ItemStack x) {
            if (loose.contains(Kind.of(x))) return true;
            for (ItemStack s : boxed) if (ItemStack.isSameItemSameComponents(s, x)) return true;
            return false;
        }
    }

    /** A shulker box of the player, read once; {@link #flush} writes it back. */
    private static final class OwnBox {
        final ItemSource source;
        final int slot;
        final NonNullList<ItemStack> items;
        boolean dirty;
        boolean gone;

        OwnBox(ItemSource source, int slot, ItemStack box) {
            this.source = source;
            this.slot = slot;
            this.items = Shulkers.read(box);
        }

        void flush() {
            if (!dirty || gone) return;
            Shulkers.write(source.get(slot), items);
            source.save();
            dirty = false;
        }
    }

    /** Something to put away: a loose slot, or one slot of a mixed box. */
    private interface Pile {
        ItemStack peek();

        void take(int n);
    }

    private static Pile loose(ItemSource source, int slot) {
        return new Pile() {
            @Override public ItemStack peek() { return source.get(slot); }
            @Override public void take(int n) { source.extract(slot, n); }
        };
    }

    private static Pile inside(OwnBox box, int index) {
        return new Pile() {
            @Override public ItemStack peek() { return box.items.get(index); }
            @Override public void take(int n) {
                box.items.get(index).shrink(n);
                if (box.items.get(index).isEmpty()) box.items.set(index, ItemStack.EMPTY);
                box.dirty = true;
            }
        };
    }

    /**
     * @param sources INVENTORY and BACKPACK sources from one {@code ItemSources.of} call
     * @param allowed  which items may move (blacklist, item filter); protected ones are refused on top of it
     * @param openable which filled boxes of the player may be used (a blacklisted box colour is left alone)
     */
    public static Outcome run(List<ItemSource> sources, List<NearbyContainers.Found> containers, Predicate<ItemStack> allowed,
                              Predicate<ItemStack> openable, Options opt) {
        QuickStack q = new QuickStack(opt);
        for (NearbyContainers.Found f : containers) q.dests.add(q.new Dest(f));
        q.collectAndRun(sources, s -> !SpecialItems.isProtected(s) && allowed.test(s),
                s -> !SpecialItems.isProtected(s) && openable.test(s));
        if (q.moved > 0) for (NearbyContainers.Found f : containers) if (q.touched.contains(f.pos())) f.container().setChanged();
        return new Outcome(q.moved, q.touched, q.movedTypes, q.heldBack);
    }

    private void collectAndRun(List<ItemSource> sources, Predicate<ItemStack> allowed, Predicate<ItemStack> openable) {
        List<Pile> piles = new ArrayList<>();
        List<OwnBox> uniform = new ArrayList<>();
        List<OwnBox> boxes = new ArrayList<>();
        for (ItemSource source : sources) {
            boolean openBoxes = source.type() != ItemSource.Type.INVENTORY || opt.inventoryShulkers;
            for (int i = 0; i < source.size(); i++) {
                ItemStack s = source.get(i);
                if (s.isEmpty()) continue;
                if (!Shulkers.isShulkerItem(s)) {
                    if (allowed.test(s)) piles.add(loose(source, i));
                    continue;
                }
                if (isEmptyBox(s)) {
                    // the player's empty boxes are theirs; only an explicit assignment moves them
                    if (opt.assigned.apply(s.getItem()) != null && allowed.test(s)) piles.add(loose(source, i));
                    continue;
                }
                if (!openBoxes || !Shulkers.usable(s) || !openable.test(s)) continue;
                OwnBox box = new OwnBox(source, i, s);
                boxes.add(box);
                if (isUniform(box.items)) {
                    if (allowed.test(first(box.items))) uniform.add(box);
                } else {
                    for (int k = 0; k < box.items.size(); k++) {
                        ItemStack in = box.items.get(k);
                        if (!in.isEmpty() && allowed.test(in)) piles.add(inside(box, k));
                    }
                }
            }
        }
        try {
            for (OwnBox box : uniform) wholeBox(box);
            for (Pile pile : piles) put(pile);
        } finally {
            for (OwnBox box : boxes) box.flush();
        }
    }

    private List<Dest> targets(ItemStack x) {
        Set<BlockPos> only = opt.assigned.apply(x.getItem());
        List<Dest> out = new ArrayList<>();
        for (Dest d : dests) if (only != null ? only.contains(d.pos) : d.holds(x)) out.add(d);
        return out;
    }

    private void done(Dest d, Kind kind, int n) {
        moved += n;
        touched.add(d.pos);
        movedTypes.add(kind);
    }

    private void heldBack(ItemStack x, int n) {
        if (n > 0 && opt.assigned.apply(x.getItem()) != null) heldBack.merge(x.getItem(), n, Integer::sum);
    }

    /** A box holding one item: complete that item's boxes from it, then move it whole if anything is left. */
    private void wholeBox(OwnBox box) {
        ItemStack x = first(box.items).copy();
        Kind kind = Kind.of(x);
        List<Dest> targets = targets(x);
        List<Dest> poured = new ArrayList<>();
        if (opt.shulkers) {
            for (Dest d : targets) {
                for (int j = 0; j < d.c.getContainerSize(); j++) {
                    ItemStack there = d.c.getItem(j);
                    if (!Shulkers.usable(there)) continue;
                    NonNullList<ItemStack> inner = Shulkers.read(there);
                    if (!isUniform(inner) || !ItemStack.isSameItemSameComponents(first(inner), x)) continue;
                    int n = 0;
                    for (int k = 0; k < box.items.size(); k++) {
                        ItemStack own = box.items.get(k);
                        if (own.isEmpty()) continue;
                        ItemStack rest = own.copy();
                        ShulkerOps.insert(inner, rest);
                        if (rest.getCount() == own.getCount()) continue;
                        n += own.getCount() - rest.getCount();
                        box.items.set(k, rest.isEmpty() ? ItemStack.EMPTY : rest);
                        box.dirty = true;
                    }
                    if (n > 0) {
                        Shulkers.write(there, inner);
                        d.c.setChanged();
                        done(d, kind, n);
                        if (!poured.contains(d)) poured.add(d);
                    }
                }
            }
        }
        int left = count(box.items);
        if (left == 0) return; // emptied: the player keeps the box
        List<Dest> order = new ArrayList<>(poured);
        for (Dest d : targets) if (!order.contains(d)) order.add(d);
        box.flush();
        ItemStack stack = box.source.get(box.slot);
        for (Dest d : order) {
            int j = freeSlot(d.c, stack);
            if (j < 0) continue;
            ItemStack out = box.source.extract(box.slot, 1);
            if (out.isEmpty()) return;
            box.gone = true;
            d.c.setItem(j, out);
            d.c.setChanged();
            done(d, kind, left);
            return;
        }
        heldBack(x, left);
    }

    private void put(Pile pile) {
        ItemStack x = pile.peek().copy();
        if (x.isEmpty()) return;
        Kind kind = Kind.of(x);
        List<Dest> targets = targets(x);
        if (opt.shulkers && x.getItem().canFitInsideContainerItems() && !Shulkers.isShulkerItem(x)) {
            // boxes of just this item first, then mixed ones that hold it
            for (boolean pure : new boolean[]{true, false}) {
                for (Dest d : targets) {
                    for (int j = 0; j < d.c.getContainerSize() && !pile.peek().isEmpty(); j++) {
                        ItemStack there = d.c.getItem(j);
                        if (!Shulkers.usable(there)) continue;
                        NonNullList<ItemStack> inner = Shulkers.read(there);
                        if (inner.stream().noneMatch(s -> ItemStack.isSameItemSameComponents(s, x))) continue;
                        if (isUniform(inner) != pure) continue;
                        intoBox(pile, d, there, inner, kind);
                    }
                }
            }
            // unstackable things (tools, books) would take a whole box per kind: they do not open one
            if (opt.fillEmpty && x.getMaxStackSize() > 1) {
                for (Dest d : targets) {
                    while (!pile.peek().isEmpty()) {
                        int j = emptyBox(d.c);
                        if (j < 0) break;
                        ItemStack there = d.c.getItem(j);
                        if (!intoBox(pile, d, there, Shulkers.read(there), kind)) break;
                    }
                }
            }
        }
        for (Dest d : targets) {
            ItemStack now = pile.peek();
            if (now.isEmpty()) return;
            int before = now.getCount();
            ItemStack rest = HopperBlockEntity.addItem(null, d.c, now.copy(), null);
            int n = before - rest.getCount();
            if (n > 0) {
                pile.take(n);
                done(d, kind, n);
            }
        }
        heldBack(x, pile.peek().getCount());
    }

    private boolean intoBox(Pile pile, Dest d, ItemStack box, NonNullList<ItemStack> inner, Kind kind) {
        ItemStack rest = pile.peek().copy();
        int before = rest.getCount();
        ShulkerOps.insert(inner, rest);
        int n = before - rest.getCount();
        if (n <= 0) return false;
        Shulkers.write(box, inner);
        pile.take(n);
        d.c.setChanged();
        done(d, kind, n);
        return true;
    }

    /** An empty single box in the container, or one just taken off a stack of empty boxes (needs a free slot), or -1. */
    private static int emptyBox(Container c) {
        for (int i = 0; i < c.getContainerSize(); i++) {
            ItemStack s = c.getItem(i);
            if (Shulkers.usable(s) && isEmptyBox(s)) return i;
        }
        for (int i = 0; i < c.getContainerSize(); i++) {
            ItemStack stack = c.getItem(i);
            if (!Shulkers.isStackedEmpty(stack)) continue;
            int free = freeSlot(c, stack.copyWithCount(1));
            if (free < 0) return -1;
            c.setItem(free, stack.copyWithCount(1));
            stack.shrink(1);
            c.setChanged();
            return free;
        }
        return -1;
    }

    private static int freeSlot(Container c, ItemStack s) {
        for (int i = 0; i < c.getContainerSize(); i++) {
            if (c.getItem(i).isEmpty() && c.canPlaceItem(i, s)
                    && (!(c instanceof WorldlyContainer w) || w.canPlaceItemThroughFace(i, s, null))) return i;
        }
        return -1;
    }

    private static boolean isEmptyBox(ItemStack s) {
        return !s.has(DataComponents.CONTAINER_LOOT)
                && !s.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItems().iterator().hasNext();
    }

    private static ItemStack first(NonNullList<ItemStack> items) {
        for (ItemStack s : items) if (!s.isEmpty()) return s;
        return ItemStack.EMPTY;
    }

    /** Holds something and all of it is the same item with the same components. */
    private static boolean isUniform(NonNullList<ItemStack> items) {
        ItemStack first = first(items);
        if (first.isEmpty()) return false;
        for (ItemStack s : items) if (!s.isEmpty() && !ItemStack.isSameItemSameComponents(s, first)) return false;
        return true;
    }

    private static int count(NonNullList<ItemStack> items) {
        int n = 0;
        for (ItemStack s : items) n += s.getCount();
        return n;
    }
}
