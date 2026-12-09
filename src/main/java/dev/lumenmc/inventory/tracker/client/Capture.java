package dev.lumenmc.inventory.tracker.client;

import dev.lumenmc.inventory.tracker.logic.Aggregator;
import dev.lumenmc.inventory.tracker.logic.ContainerRecord;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

/**
 * Notices which container you open (the block you right-clicked), keeps a snapshot of its slots while the screen is open and stores it
 * when the screen closes. Also forgets remembered containers whose block is gone once their chunk is loaded again.
 */
final class Capture {
    private static final int SETTLE_TICKS = 3;
    private static final long USE_WINDOW_MS = 5000;

    private static BlockPos usedPos;
    private static String usedDim = "";
    private static long usedAt;

    private static AbstractContainerScreen<?> open;
    private static boolean tracking;
    private static BlockPos openPos;
    private static String openDim = "";
    private static int ticks;
    private static List<Aggregator.Stack> snapshot;
    private static int sweep;

    private Capture() {}

    /** Forgets any half-seen container (called on join and disconnect so a stale snapshot never lands in another world). */
    static void reset() {
        usedPos = null;
        usedDim = "";
        usedAt = 0;
        open = null;
        tracking = false;
        openPos = null;
        openDim = "";
        ticks = 0;
        snapshot = null;
        sweep = 0;
    }

    static void register() {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide()) {
                usedPos = hit.getBlockPos();
                usedDim = level.dimension().identifier().toString();
                usedAt = System.currentTimeMillis();
            }
            return InteractionResult.PASS;
        });
    }

    /** "chest", "barrel", "shulker" or null (anything else, ender chests included). */
    static String kindOf(BlockState s) {
        if (s.getBlock() instanceof ChestBlock) return "chest";
        if (s.getBlock() instanceof BarrelBlock) return "barrel";
        if (s.getBlock() instanceof ShulkerBoxBlock) return "shulker";
        return null;
    }

    static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null || !ClientConfig.get().enabled) return;
        if (mc.gui.screen() instanceof AbstractContainerScreen<?> acs && isStorageMenu(acs.getMenu())) {
            if (open != acs) begin(mc, acs);
            if (tracking && ++ticks >= SETTLE_TICKS) snapshot = read(mc, acs.getMenu());
        } else if (open != null) {
            finish(mc);
        }
        if (ClientConfig.get().forgetBroken && ++sweep >= 40) {
            sweep = 0;
            forgetBroken(mc);
        }
    }

    private static boolean isStorageMenu(AbstractContainerMenu m) { return m instanceof ChestMenu || m instanceof ShulkerBoxMenu; }

    private static void begin(Minecraft mc, AbstractContainerScreen<?> acs) {
        open = acs;
        ticks = 0;
        snapshot = null;
        tracking = false;
        BlockPos pos = usedPos;
        long at = usedAt;
        usedPos = null; // one right-click opens at most one screen
        if (pos == null || System.currentTimeMillis() - at > USE_WINDOW_MS) return;
        String kind = kindOf(mc.level.getBlockState(pos));
        if (kind == null || (acs.getMenu() instanceof ShulkerBoxMenu) != kind.equals("shulker")) return;
        tracking = true;
        openPos = pos;
        openDim = usedDim;
    }

    private static List<Aggregator.Stack> read(Minecraft mc, AbstractContainerMenu menu) {
        List<Aggregator.Stack> out = new ArrayList<>();
        for (Slot slot : menu.slots) {
            if (slot.container == mc.player.getInventory()) continue;
            ItemStack st = slot.getItem();
            if (st.isEmpty()) continue;
            out.add(new Aggregator.Stack(BuiltInRegistries.ITEM.getKey(st.getItem()).toString(), st.getCount()));
        }
        return out;
    }

    private static void finish(Minecraft mc) {
        boolean ok = tracking && snapshot != null;
        BlockPos pos = openPos;
        String dim = openDim;
        List<Aggregator.Stack> snap = snapshot;
        open = null;
        tracking = false;
        snapshot = null;
        if (!ok || mc.level == null || !mc.level.dimension().identifier().toString().equals(dim)) return;
        BlockState s = mc.level.getBlockState(pos);
        String kind = kindOf(s);
        if (kind == null) return;
        ContainerRecord r = new ContainerRecord(dim, pos.getX(), pos.getY(), pos.getZ(), kind, Aggregator.aggregate(snap), System.currentTimeMillis());
        if (s.getBlock() instanceof ChestBlock && s.hasProperty(ChestBlock.TYPE) && s.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            BlockPos other = pos.relative(ChestBlock.getConnectedDirection(s));
            // the same key whichever half was clicked: the lower x (then lower z) half is the primary one
            BlockPos first = other.getX() < pos.getX() || other.getX() == pos.getX() && other.getZ() < pos.getZ() ? other : pos;
            BlockPos second = first == pos ? other : pos;
            r.x = first.getX();
            r.y = first.getY();
            r.z = first.getZ();
            r.withSecond(second.getX(), second.getY(), second.getZ());
        }
        Tracker.record(r);
    }

    /** A remembered container whose block is loaded and is no longer a container is forgotten (broken, or replaced). */
    private static void forgetBroken(Minecraft mc) {
        String dim = mc.level.dimension().identifier().toString();
        List<ContainerRecord> gone = new ArrayList<>();
        for (ContainerRecord r : Tracker.data().all()) {
            if (!r.dim.equals(dim)) continue;
            if (missing(mc.level, r.x, r.y, r.z) || r.dbl && missing(mc.level, r.x2, r.y2, r.z2)) gone.add(r);
        }
        if (gone.isEmpty()) return;
        for (ContainerRecord r : gone) Tracker.data().remove(r);
        Tracker.save();
    }

    private static boolean missing(Level level, int x, int y, int z) {
        BlockPos p = new BlockPos(x, y, z);
        return level.hasChunkAt(p) && kindOf(level.getBlockState(p)) == null;
    }
}
