package dev.lumenmc.inventory.chest.job;

import dev.lumenmc.inventory.chest.ChestModule;
import dev.lumenmc.inventory.chest.data.ModConfig;
import dev.lumenmc.inventory.chest.group.GroupMode;
import dev.lumenmc.inventory.chest.group.Grouper;
import dev.lumenmc.inventory.chest.net.ProgressPayload;
import dev.lumenmc.inventory.chest.filter.ItemMatcher;
import dev.lumenmc.inventory.core.ShulkerHandle;
import dev.lumenmc.inventory.core.SpecialItems;
import dev.lumenmc.inventory.core.backpack.BackpackBridge;
import dev.lumenmc.inventory.core.backpack.BackpackShulkers;
import dev.lumenmc.inventory.core.source.NearbyContainers;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * One player's organize run. Phases: SCAN (incremental) -> MOVE (time-budgeted batches).
 * Only touched from the server thread.
 */
public final class OrganizeJob {
    private enum Phase { SCAN, MOVE, FINISHED }

    private record Source(BlockEntity entity, Container container) {}

    private record Ref(Source source, int slot, String sortKey) {}

    /** Player-chosen limits for one run. Matchers are never null. */
    public record Options(GroupMode mode, int radius, boolean mixOverflow, ItemMatcher include, ItemMatcher exclude) {}

    private final ServerPlayer player;
    private final Consumer<ProgressPayload> reporter;
    private final ItemMatcher serverBlack;
    private final ItemMatcher serverWhite;
    private final ItemMatcher include;
    private final ItemMatcher exclude;
    private final ServerLevel level;
    private final GroupMode mode;
    private final boolean mixOverflow;
    private final BlockPos center;
    private final int radius;
    private final ModConfig cfg = ModConfig.get();

    private Phase phase = Phase.SCAN;
    private int scanCursor;
    private final int side;
    private final List<Source> sources = new ArrayList<>();
    private List<Ref> refs;
    private int refCursor;
    private List<ShulkerBin> bins;
    private BinPlanner planner;
    private BackpackShulkers backpack;
    private StackPeeler peeler;
    private int moved;
    private int leftover;
    private final Set<Container> usedChests = new HashSet<>();
    private int lastReport;
    private int ticks;
    /** A run that has not ended after this many ticks (10 minutes) is stopped, whatever the cause: it must never hold the player forever. */
    static final int MAX_TICKS = 20 * 60 * 10;

    public OrganizeJob(ServerPlayer player, Options o, Consumer<ProgressPayload> reporter) {
        this.player = player;
        this.reporter = reporter;
        this.level = player.level();
        this.mode = o.mode();
        this.mixOverflow = o.mixOverflow();
        this.include = o.include();
        this.exclude = o.exclude();
        this.serverBlack = ItemMatcher.parse(cfg.blacklist);
        this.serverWhite = ItemMatcher.parse(cfg.whitelist);
        this.center = player.blockPosition();
        this.radius = Math.max(1, Math.min(o.radius(), cfg.maxRadius));
        this.side = this.radius * 2 + 1;
    }

    public boolean isFinished() {
        return phase == Phase.FINISHED;
    }

    public void cancel() {
        if (phase == Phase.FINISHED) return;
        finishMove();
        finish(ProgressPayload.CANCELLED);
    }

    /** Called once per server tick. */
    public void tick() {
        if (phase == Phase.FINISHED) return;
        if (!player.isAlive() || player.level() != level
                || player.blockPosition().distSqr(center) > (double) (radius + 8) * (radius + 8)) {
            cancel();
            return;
        }
        if (++ticks > MAX_TICKS) {
            ChestModule.LOGGER.warn("LumenInventory organize run took more than {} ticks, stopping it", MAX_TICKS);
            cancel();
            return;
        }
        try {
            if (phase == Phase.SCAN) scanStep();
            if (phase == Phase.MOVE) moveStep();
        } catch (RuntimeException | LinkageError e) {
            // (a LumenBackpacks that does not match is a LinkageError: it must not escape into the server tick)
            // Every move is applied to chest and shulker inside one tick, so stopping here never leaves items half moved.
            ChestModule.LOGGER.error("LumenInventory job failed, stopping it", e);
            try {
                finishMove(); // items already taken from chests must reach their shulkers (or the floor)
            } catch (RuntimeException | LinkageError e2) {
                ChestModule.LOGGER.error("LumenInventory could not flush after a failure", e2);
            }
            phase = Phase.FINISHED;
            try {
                report(ProgressPayload.CANCELLED);
            } catch (RuntimeException | LinkageError e3) {
                ChestModule.LOGGER.error("LumenInventory could not report the failure", e3);
            }
        }
    }

    private void scanStep() {
        long total = (long) side * side * side;
        int budget = cfg.scanBlocksPerTick;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        while (budget-- > 0 && scanCursor < total) {
            int i = scanCursor++;
            int x = i % side - radius;
            int y = (i / side) % side - radius;
            int z = i / (side * side) - radius;
            pos.set(center.getX() + x, center.getY() + y, center.getZ() + z);
            if (!level.hasChunkAt(pos)) continue;
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof Container c && acceptSource(be, pos)) sources.add(new Source(be, c));
        }
        if (scanCursor >= total) {
            startMove();
        } else if (level.getGameTime() % 10 == 0) {
            report(ProgressPayload.SCANNING);
        }
    }

    /**
     * Only plain storage is touched: chests (also trapped), barrels and, if enabled, placed shulker boxes. Furnaces,
     * hoppers, brewing stands, crafters and the like are left alone, as are chests with an unopened loot table.
     */
    private boolean acceptSource(BlockEntity be, BlockPos pos) {
        if (be instanceof ShulkerBoxBlockEntity) {
            if (!cfg.includePlacedShulkers) return false;
        } else if (!(be instanceof ChestBlockEntity) && !(be instanceof BarrelBlockEntity)) {
            return false;
        }
        if (!NearbyContainers.usable(player, level, be)) return false;
        if (level.getBlockState(pos).getBlock() instanceof ChestBlock && ChestBlock.isChestBlockedAt(level, pos)) {
            return false;
        }
        return true;
    }

    private void startMove() {
        bins = new ArrayList<>();
        var inv = player.getInventory();
        for (int i = StackPeeler.FIRST_SLOT; i < StackPeeler.END_SLOT; i++) {
            ItemStack s = inv.getItem(i);
            if (ShulkerBin.isShulker(s)) bins.add(new ShulkerBin(i, s, mode));
        }
        // Shulkers inside the equipped backpack come after the inventory ones, so those fill first.
        backpack = cfg.useBackpackShulkers ? BackpackBridge.shulkers(player) : null;
        if (backpack != null) {
            backpack.begin();
            for (ShulkerHandle h : backpack.handles()) bins.add(new ShulkerBin(h, mode));
        }
        planner = new BinPlanner(bins, mode, mixOverflow);
        peeler = new StackPeeler(inv, bins, mode);
        planner.setExpander(() -> {
            ShulkerBin b = peeler.peel();
            if (b != null) player.containerMenu.broadcastChanges();
            return b;
        });
        refs = new ArrayList<>();
        for (Source src : sources) {
            Container c = src.container();
            for (int slot = 0; slot < c.getContainerSize(); slot++) {
                ItemStack s = c.getItem(slot);
                if (s.isEmpty() || !movable(s)) continue;
                refs.add(new Ref(src, slot, Grouper.key(s, mode) + "|" + Grouper.itemId(s)));
            }
        }
        refs.sort(Comparator.comparing(Ref::sortKey));
        phase = Phase.MOVE;
        boolean noBins = bins.isEmpty() && !peeler.hasStacks();
        if (noBins || refs.isEmpty()) {
            finish(noBins ? ProgressPayload.NO_SPACE : ProgressPayload.DONE);
        }
    }

    private boolean movable(ItemStack s) {
        if (ShulkerBin.isShulker(s) || !s.getItem().canFitInsideContainerItems()) return false;
        if (SpecialItems.carriesBackpack(s)) return false;
        // Block lists naming the base item still protect a mirror or power item; allow lists do not pick it up.
        if (serverBlack.matches(s) || exclude.matches(s)) return false;
        boolean own = SpecialItems.isOwnType(s);
        if (!serverWhite.isEmpty() && (own || !serverWhite.matches(s))) return false;
        return include.isEmpty() || !own && include.matches(s);
    }

    private void moveStep() {
        // Re-read every shulker: the player may have changed, moved or dropped them since the last tick.
        if (backpack != null) backpack.begin();
        for (ShulkerBin b : bins) b.refresh(player.getInventory());
        long deadline = System.nanoTime() + cfg.maxMicrosPerTick * 1000L;
        int stacks = 0;
        while (refCursor < refs.size() && stacks < cfg.maxStacksPerTick && System.nanoTime() < deadline) {
            Ref r = refs.get(refCursor++);
            Source src = r.source();
            // A chest broken or unloaded since the scan keeps its old item list in memory (its items were already
            // dropped), so it must never be read again.
            if (src.entity().isRemoved() || level.getBlockEntity(src.entity().getBlockPos()) != src.entity()) continue;
            Container chest = src.container();
            ItemStack s = chest.getItem(r.slot());
            if (s.isEmpty() || !movable(s)) continue;
            stacks++;
            int before = s.getCount();
            ItemStack rest = planner.place(s);
            int done = before - rest.getCount();
            if (done > 0) {
                moved += done;
                chest.setItem(r.slot(), rest.isEmpty() ? ItemStack.EMPTY : rest);
                chest.setChanged();
                usedChests.add(chest);
            }
            leftover += rest.getCount();
        }
        flushBins();
        if (refCursor >= refs.size()) {
            finish(leftover > 0 ? ProgressPayload.NO_SPACE : ProgressPayload.DONE);
        } else if (level.getGameTime() - lastReport >= 10) {
            report(ProgressPayload.MOVING);
        }
    }

    private void flushBins() {
        boolean any = false;
        for (ShulkerBin b : bins) {
            if (b.isDirty()) {
                b.writeBack(player.getInventory(), this::dropAtPlayer);
                any = true;
            }
        }
        if (any) {
            player.getInventory().setChanged();
            player.containerMenu.broadcastChanges();
        }
    }

    /** Last-resort safety net: an item that has nowhere to go lands at the player's feet instead of vanishing. */
    private void dropAtPlayer(ItemStack stack) {
        if (stack.isEmpty()) return;
        var e = new net.minecraft.world.entity.item.ItemEntity(level, player.getX(), player.getY() + 0.5, player.getZ(),
                stack.copy());
        e.setDefaultPickUpDelay();
        level.addFreshEntity(e);
    }

    private void finishMove() {
        if (bins != null) flushBins();
    }

    private void finish(int state) {
        finishMove();
        phase = Phase.FINISHED;
        report(state);
    }

    private void report(int state) {
        lastReport = (int) level.getGameTime();
        int left = refs == null ? sources.size() : refs.size() - refCursor;
        int shulkers = 0;
        boolean mixed = false;
        if (bins != null) {
            for (ShulkerBin b : bins) {
                if (!b.isTouched()) continue;
                shulkers++;
                mixed |= b.distinctItems() > 1;
            }
        }
        reporter.accept(new ProgressPayload(state, moved, Math.max(0, left), leftover, usedChests.size(), shulkers,
                mixed));
    }
}
