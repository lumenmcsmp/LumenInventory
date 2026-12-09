package dev.lumenmc.inventory.core.backpack;

import dev.lumenmc.backpacks.BackpackData;
import dev.lumenmc.backpacks.BackpackLayout;
import dev.lumenmc.backpacks.BackpackMenu;
import dev.lumenmc.backpacks.BackpackRules;
import dev.lumenmc.backpacks.BackpackSize;
import dev.lumenmc.backpacks.WornBackpack;
import dev.lumenmc.backpacks.api.Backpacks;
import dev.lumenmc.backpacks.api.ItemContainerView;
import dev.lumenmc.backpacks.api.ItemContainers;
import dev.lumenmc.backpacks.power.AutoSwitch;
import dev.lumenmc.inventory.core.ShulkerHandle;
import dev.lumenmc.inventory.core.Shulkers;
import dev.lumenmc.inventory.core.source.ItemSource;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** The only class that touches LumenBackpacks types. Reach it through {@link BackpackBridge}. */
final class BackpackImpl {
    private BackpackImpl() {}

    static boolean isBackpackMenu(AbstractContainerMenu menu) {
        return menu instanceof BackpackMenu;
    }

    /**
     * Server side: the window only shows a scrolled slice, so the slots to act on are built over the WHOLE storage (27..108
     * effective slots). Visible slots the caller already dropped (ignored slots) stay out, mapped through their real index.
     * On the client (a plain chest menu) the list passes through unchanged.
     */
    static List<Slot> filter(AbstractContainerMenu menu, List<Slot> other) {
        if (!(menu instanceof BackpackMenu bm)) return other;
        int total = Math.min(bm.totalStorageSlots(), BackpackLayout.STORAGE_MAX);
        int visible = Math.min(bm.visibleStorageSlots(), bm.slots.size());
        Set<Integer> shown = new HashSet<>(), allowed = new HashSet<>();
        for (int i = 0; i < visible; i++) {
            int real = bm.slots.get(i).getContainerSlot();
            if (BackpackSlots.isStorage(real, total)) shown.add(real);
        }
        for (Slot s : other) if (s.index < visible && BackpackSlots.isStorage(s.getContainerSlot(), total)) allowed.add(s.getContainerSlot());
        List<Slot> out = new ArrayList<>();
        for (int i = 0; i < total; i++) {
            if (shown.contains(i) && !allowed.contains(i)) continue;
            out.add(new StorageSlot(bm.serverContainer(), i));
        }
        return out;
    }

    static void resync(AbstractContainerMenu menu) {
        if (menu instanceof BackpackMenu bm) bm.broadcastFullState();
    }

    /** A slot over one real storage index of the backpack container, with the backpack's own placement rules. */
    private static final class StorageSlot extends Slot {
        private final int real;

        StorageSlot(Container c, int real) {
            super(c, real, 0, 0);
            this.real = real;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return BackpackRules.canPlace(real, stack) && BackpackBridge.fitsSize(this, stack);
        }
    }

    static boolean isStorage(Slot slot) {
        return slot instanceof StorageSlot;
    }

    /** The open menu's container holds all {@code BackpackLayout.TOTAL} slots, so the cap counts tools and upgrades too. */
    static boolean fitsSize(Slot slot, ItemStack stack) {
        return !(slot instanceof StorageSlot s && s.container instanceof SimpleContainer c) || BackpackSize.fits(c.getItems(), s.real, stack);
    }

    static boolean mayAcquire(Player player, ItemStack incoming, ItemStack leaving) {
        if (Backpacks.mayAcquire(player, incoming, leaving)) return true;
        if (player instanceof ServerPlayer sp && sp.connection != null) Backpacks.refused(sp);
        return false;
    }

    static void restoreHand(ServerPlayer player) {
        AutoSwitch.restore(player);
    }

    static int loanSlot(ServerPlayer player) {
        var note = BackpackData.swap(WornBackpack.get(player));
        return note.isEmpty() ? -1 : note.getIntOr("hand", -1);
    }

    static List<ItemSource> sources(ServerPlayer player, boolean storage, boolean shulkers) {
        List<ItemContainerView> bags = ItemContainers.backpacksOf(player);
        List<ItemSource> out = new ArrayList<>();
        if (storage) for (ItemContainerView bag : bags) out.add(new ViewSource(ItemSource.Type.BACKPACK, bag));
        if (!shulkers) return out;
        for (ItemContainerView bag : bags) {
            for (ItemContainerView box : ItemContainers.childrenOf(bag)) {
                if (Shulkers.usable(box.owner())) out.add(new ViewSource(ItemSource.Type.BACKPACK_SHULKER, box));
            }
        }
        return out;
    }

    private record ViewSource(ItemSource.Type type, ItemContainerView view) implements ItemSource {
        @Override
        public int size() {
            return view.size();
        }

        @Override
        public ItemStack get(int slot) {
            return view.get(slot);
        }

        @Override
        public void save() {
            view.commit();
        }

        @Override
        public ItemStack owner() {
            return view.owner();
        }

        @Override
        public ItemStack extract(int slot, int count) {
            ItemStack in = view.get(slot);
            if (in.isEmpty() || count <= 0) return ItemStack.EMPTY;
            ItemStack out = in.split(count);
            view.commit();
            return out;
        }
    }

    static BackpackShulkers shulkers(ServerPlayer player) {
        return new Boxes(player);
    }

    /**
     * Views are short lived, so they are reopened in {@link #begin()} and shared by all handles of that tick: two shulkers of one
     * backpack are saved through the same view and never overwrite each other. If the player has the backpack open, the API hands
     * out its live menu container, so this and the player's clicks stay in sync. A shulker is addressed by (backpack index,
     * slot); whatever stack is there now wins, like with inventory slots.
     */
    private static final class Boxes implements BackpackShulkers {
        private final ServerPlayer player;
        private List<ItemContainerView> bags = List.of();
        /** Per bag, shulkers as they will be after this tick's accepted inserts (by slot): they count before being written back. */
        private final Map<Integer, Map<Integer, ItemStack>> pending = new HashMap<>();
        /** Per bag, the measured size of its contents as they will be after this tick's accepted inserts. */
        private final Map<Integer, long[]> totals = new HashMap<>();

        Boxes(ServerPlayer player) {
            this.player = player;
        }

        @Override
        public void begin() {
            bags = ItemContainers.backpacksOf(player);
            pending.clear();
            totals.clear();
        }

        @Override
        public List<ShulkerHandle> handles() {
            List<ShulkerHandle> out = new ArrayList<>();
            for (int b = 0; b < bags.size(); b++) {
                ItemContainerView bag = bags.get(b);
                for (int slot = 0; slot < bag.size(); slot++) {
                    if (Shulkers.isShulker(bag.get(slot))) out.add(new At(b, slot));
                }
            }
            return out;
        }

        private final class At implements ShulkerHandle {
            private final int bag;
            private final int slot;

            At(int bag, int slot) {
                this.bag = bag;
                this.slot = slot;
            }

            @Override
            public ItemStack current() {
                if (bag >= bags.size() || slot >= bags.get(bag).size()) return ItemStack.EMPTY;
                return bags.get(bag).get(slot);
            }

            @Override
            public void saved() {
                bags.get(bag).commit();
            }

            /**
             * The size cap counts the WHOLE backpack: storage plus tool, upgrade and ability slots. The backpack is measured once per
             * tick and the running total follows each accepted insert, so one answer costs one measurement of the shulker itself (it used to
             * re-read and re-measure the whole backpack every time, for every empty box, twice).
             */
            @Override
            public boolean fits(ItemStack after) {
                ItemContainerView view = bags.get(bag);
                Map<Integer, ItemStack> planned = pending.computeIfAbsent(bag, k -> new HashMap<>());
                long[] total = totals.computeIfAbsent(bag, k -> new long[] {BackpackSize.total(BackpackData.read(view.owner()))});
                ItemStack old = planned.getOrDefault(slot, view.get(slot));
                if (!old.isEmpty() && ItemStack.isSameItemSameComponents(old, after)) {
                    planned.put(slot, after);
                    return true;
                }
                int in = BackpackSize.of(after), out = BackpackSize.of(old);
                if (in > out && total[0] - out + in > BackpackSize.MAX_BYTES) return false;
                total[0] += in - out;
                planned.put(slot, after);
                return true;
            }
        }
    }
}
