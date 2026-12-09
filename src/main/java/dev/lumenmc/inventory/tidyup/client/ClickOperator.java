package dev.lumenmc.inventory.tidyup.client;

import dev.lumenmc.inventory.tidyup.logic.Op;
import dev.lumenmc.inventory.tidyup.logic.SortOrder;
import dev.lumenmc.inventory.tidyup.logic.StackOrder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Slow path for servers without LumenTidyUp: does the job with ordinary click packets, a few per tick.
 * Each step re-reads the live menu, so a desync or a closed menu just aborts instead of corrupting anything.
 */
public final class ClickOperator {
    private final int containerId;
    private final Op op;
    private final List<Slot> src;
    private final List<Slot> dst;
    private final SortOrder order;
    private int guard = 4000; // hard cap on steps per task
    private boolean done;

    public ClickOperator(AbstractContainerMenu menu, Op op, List<Slot> src, List<Slot> dst, SortOrder order) {
        this.containerId = menu.containerId;
        this.op = op;
        this.src = src;
        this.dst = dst;
        this.order = order;
    }

    public boolean isDone() { return done; }

    /** Runs until the per-tick packet budget is spent. */
    public void tick(Minecraft mc, int budget) {
        if (done) return;
        if (mc.player == null || mc.gameMode == null || mc.player.containerMenu.containerId != containerId
                || !mc.player.containerMenu.getCarried().isEmpty()) {
            done = true;
            return;
        }
        int used = 0;
        while (used < budget && !done && guard-- > 0) {
            int sent = op == Op.SORT ? sortStep(mc) : moveStep(mc);
            if (sent < 0) { done = true; break; }
            used += sent;
        }
        if (guard <= 0) done = true;
    }

    private void click(Minecraft mc, Slot s, ContainerInput input) {
        mc.gameMode.handleContainerInput(containerId, s.index, 0, input, mc.player);
    }

    // ---- sort ----

    private int sortStep(Minecraft mc) {
        List<Slot> usable = new ArrayList<>();
        for (Slot s : src) if (s.getItem().isEmpty() || s.mayPickup(mc.player)) usable.add(s);
        // 1) merge partial stacks of the same item
        for (int i = 0; i < usable.size(); i++) {
            ItemStack a = usable.get(i).getItem();
            if (a.isEmpty() || a.getCount() >= a.getMaxStackSize()) continue;
            for (int j = 0; j < usable.size(); j++) {
                if (i == j) continue;
                ItemStack b = usable.get(j).getItem();
                if (b.isEmpty() || b.getCount() >= b.getMaxStackSize() || !ItemStack.isSameItemSameComponents(a, b)) continue;
                // move the smaller one onto the bigger one
                Slot from = a.getCount() <= b.getCount() ? usable.get(i) : usable.get(j);
                Slot to = from == usable.get(i) ? usable.get(j) : usable.get(i);
                click(mc, from, ContainerInput.PICKUP);
                click(mc, to, ContainerInput.PICKUP);
                int sent = 2;
                if (!mc.player.containerMenu.getCarried().isEmpty()) { click(mc, from, ContainerInput.PICKUP); sent++; }
                return sent;
            }
        }
        // 2) put stacks in order by swapping the first wrong slot with the slot holding what belongs there
        List<ItemStack> pool = new ArrayList<>();
        for (Slot s : usable) if (!s.getItem().isEmpty()) pool.add(s.getItem().copy());
        if (pool.isEmpty()) return -1;
        ClientConfig cfg = ClientConfig.get();
        pool.sort(StackOrder.comparator(order, ClientRanks::creative, pool, cfg.startOverrideItems, cfg.endOverrideItems, cfg.customRules));
        for (int i = 0; i < usable.size(); i++) {
            ItemStack want = i < pool.size() ? pool.get(i) : ItemStack.EMPTY;
            Slot at = usable.get(i);
            if (ItemStack.matches(at.getItem(), want)) continue;
            for (int j = i + 1; j < usable.size(); j++) {
                if (!ItemStack.matches(usable.get(j).getItem(), want)) continue;
                click(mc, usable.get(j), ContainerInput.PICKUP);
                click(mc, at, ContainerInput.PICKUP);
                int sent = 2;
                if (!mc.player.containerMenu.getCarried().isEmpty()) { click(mc, usable.get(j), ContainerInput.PICKUP); sent++; }
                return sent;
            }
            return -1; // nothing to swap in: give up rather than loop forever
        }
        return -1; // already sorted
    }

    // ---- fill / restock / transfer via shift-click ----

    private int moveStep(Minecraft mc) {
        for (Slot from : src) {
            ItemStack st = from.getItem();
            if (st.isEmpty() || !from.mayPickup(mc.player) || skipped.contains(from.index)) continue;
            if (op == Op.STACK_FILL && !hasPartial(st)) continue;
            if (op == Op.RESTOCK && !hasType(st)) continue;
            skipped.add(from.index);
            click(mc, from, ContainerInput.QUICK_MOVE);
            return 1;
        }
        return -1;
    }

    private final java.util.Set<Integer> skipped = new java.util.HashSet<>();

    private boolean hasPartial(ItemStack st) {
        for (Slot s : dst) {
            ItemStack t = s.getItem();
            if (!t.isEmpty() && ItemStack.isSameItemSameComponents(t, st) && t.getCount() < t.getMaxStackSize()) return true;
        }
        return false;
    }

    private boolean hasType(ItemStack st) {
        for (Slot s : dst) if (!s.getItem().isEmpty() && s.getItem().getItem() == st.getItem()) return true;
        return false;
    }
}
