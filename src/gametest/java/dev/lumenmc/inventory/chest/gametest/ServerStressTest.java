package dev.lumenmc.inventory.chest.gametest;

import dev.lumenmc.inventory.chest.ChestModule;
import dev.lumenmc.inventory.chest.data.ModConfig;
import dev.lumenmc.inventory.chest.filter.ItemMatcher;
import dev.lumenmc.inventory.chest.group.GroupMode;
import dev.lumenmc.inventory.chest.job.OrganizeJob;
import dev.lumenmc.inventory.chest.net.ProgressPayload;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Headless dedicated-server stress test (run with {@code ./gradlew runServerTest}).
 * Builds 432 chests, runs the real job through the real tick loop and checks conservation,
 * grouping and tick time. Exits 0 on success, 1 on failure.
 */
public class ServerStressTest implements ModInitializer {
    private static final long MAX_TICK_NANOS = 50_000_000L;

    private enum Stage { WAIT, RUN_1, RUN_2, RUN_3, RUN_4, RUN_5, RUN_6, RUN_7, RUN_8, RUN_9, RUN_10, RUN_11, RUN_12, RUN_13, RUN_14, DONE }

    private final List<String> log = new ArrayList<>();
    private Stage stage = Stage.WAIT;
    private int waitTicks;
    private ServerPlayer player;
    private List<Container> chests;
    private Map<String, Long> before;
    private final AtomicReference<ProgressPayload> last = new AtomicReference<>();
    private long maxJobTick;
    private int jobTicks;
    private long startTick;
    private boolean failed;
    private final List<ItemStack> external = new ArrayList<>();
    private List<BlockPos> positions;
    private BlockPos runCenter;

    @Override
    public void onInitialize() {
        if (!"chest".equals(System.getProperty("lumeninventory.servertest"))) return;
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            ModConfig.get().maxRadius = 12;
            ModConfig.get().maxStacksPerTick = 64;
            ModConfig.get().maxMicrosPerTick = 1500;
        });
        ServerTickEvents.START_SERVER_TICK.register(server -> startTick = System.nanoTime());
        ServerTickEvents.END_SERVER_TICK.register(this::tick);
    }

    private void tick(MinecraftServer server) {
        long dt = System.nanoTime() - startTick;
        try {
            switch (stage) {
                case WAIT -> {
                    if (++waitTicks < 40) return;
                    ServerLevel level = server.overworld();
                    BlockPos center = StressSupport.groundCenter(level, 1000, 1000);
                    player = FakePlayer.get(level);
                    new SpecialItemsCheck(player, this::fail).run();
                    log("special items checked");
                    new BackpackCapCheck(player, this::fail).run();
                    log("backpack size cap checked");
                    PeelSameSlotCheck.run(player, this::fail);
                    new EmptyBoxesPerfCheck(player, this::fail).run();
                    log("empty boxes in a near-cap backpack checked");
                    log("peel into a freed slot checked");
                    player.setPos(center.getX() + 0.5, center.getY(), center.getZ() + 0.5);
                    chests = StressSupport.buildChests(level, center, 12, 3, 42L);
                    log("chests built: " + chests.size());
                    // operator command: set an option, check it applied and was clamped, then put it back
                    var cfg = dev.lumenmc.inventory.chest.data.ModConfig.get();
                    int oldRadius = cfg.maxRadius;
                    server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "lumen chesttoshulker set maxRadius 20");
                    if (cfg.maxRadius != 20) fail("/lumen chesttoshulker set maxRadius 20 did not apply: " + cfg.maxRadius);
                    server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "lumen chesttoshulker set maxRadius 9999");
                    if (cfg.maxRadius != 48) fail("/lumen chesttoshulker set maxRadius 9999 was not clamped to 48: " + cfg.maxRadius);
                    cfg.maxRadius = oldRadius;
                    dev.lumenmc.inventory.chest.data.ModConfig.save();
                    stage = Stage.RUN_1;
                    prepareRun(1, 30);
                }
                case RUN_1 -> checkRun(server, dt, 1, Stage.RUN_2);
                case RUN_2 -> checkRun(server, dt, 2, Stage.RUN_3);
                case RUN_3 -> checkRun(server, dt, 3, Stage.RUN_4);
                case RUN_4 -> checkRun(server, dt, 4, Stage.RUN_5);
                case RUN_5 -> checkRun(server, dt, 5, Stage.RUN_6);
                case RUN_6 -> checkRun(server, dt, 6, Stage.RUN_7);
                case RUN_7 -> checkRun(server, dt, 7, Stage.RUN_8);
                case RUN_8 -> checkRun(server, dt, 8, Stage.RUN_9);
                case RUN_9 -> checkRun(server, dt, 9, Stage.RUN_10);
                case RUN_10 -> checkRun(server, dt, 10, Stage.RUN_11);
                case RUN_11 -> checkRun(server, dt, 11, Stage.RUN_12);
                case RUN_12 -> checkRun(server, dt, 12, Stage.RUN_13);
                case RUN_13 -> checkRun(server, dt, 13, Stage.RUN_14);
                case RUN_14 -> checkRun(server, dt, 14, Stage.DONE);
                case DONE -> {}
            }
        } catch (Throwable t) {
            log("EXCEPTION: " + t);
            for (StackTraceElement e : t.getStackTrace()) log("  at " + e);
            failed = true;
            finish();
        }
    }

    private void prepareRun(int run, int shulkers) {
        if (run > 1) refill();
        if (run == 5) { // 2 in the inventory, 20 in the worn backpack (closed)
            StressSupport.giveShulkers(player, 2);
            BackpackStress.setup(player, 20, false);
            player.getInventory().setItem(9, new ItemStack(net.minecraft.world.item.Items.SHULKER_BOX));
            player.getInventory().setItem(10, new ItemStack(net.minecraft.world.item.Items.SHULKER_BOX));
        } else if (run == 6) { // nothing in the inventory, 20 in the worn backpack, backpack OPEN while the job runs
            // a FakePlayer has no connection and cannot open menus: use a detached real ServerPlayer like LumenBackpacks' own test
            ServerPlayer old = player;
            player = BackpackStress.menuPlayer(server(), old);
            BackpackStress.setup(player, 20, true);
        } else if (run == 7) { // 108-slot backpack, 20 shulkers only in hidden rows (slots 60..79), closed, none in the inventory
            BackpackStress.setup(player, 20, false, 60);
        } else if (run == 8) { // same, backpack OPEN (scrolled to the top, so the shulkers are not even visible)
            ServerPlayer old = player;
            player = BackpackStress.menuPlayer(server(), old);
            BackpackStress.setup(player, 20, true, 60);
        } else if (run == 9) {
            hardCases();
        } else if (run == 10) {
            BackpackStress.setup(player, 0, false);
            dev.lumenmc.backpacks.WornBackpack.set(player, ItemStack.EMPTY);
            StressSupport.giveShulkers(player, 30);
        } else if (run >= 11) {
            stackedBag(run);
        } else {
            BackpackStress.setup(player, 0, false);
            dev.lumenmc.backpacks.WornBackpack.set(player, ItemStack.EMPTY);
            StressSupport.giveShulkers(player, shulkers);
        }
        before = StressSupport.count(chests, player);
        runCenter = player.blockPosition();
        if (run >= 9) before = StressSupport.countExact((ServerLevel) player.level(), StressSupport.positions(chests), player, runCenter);
        last.set(null);
        maxJobTick = 0;
        jobTicks = 0;
        GroupMode mode = run == 3 || run == 6 || run == 8 || run == 13 ? GroupMode.MIXED : GroupMode.PER_ITEM;
        external.clear();
        positions = StressSupport.positions(chests);
        if (run == 4) before = StressSupport.countLive((ServerLevel) player.level(), positions, player, external);
        boolean mix = false;
        log("run " + run + ": mode=" + mode + " shulkers=" + shulkers + " items=" + before.values().stream().mapToLong(l -> l).sum());
        ChestModule.startJob(player, new OrganizeJob.Options(mode, 12, mix, ItemMatcher.NONE, ItemMatcher.NONE),
                last::set);
    }

    private MinecraftServer server() {
        return player.level().getServer();
    }

    private void refill() {
        // restore chest contents deterministically by rebuilding (same seed, same positions)
        ServerLevel level = (ServerLevel) player.level();
        BlockPos c = player.blockPosition();
        chests = StressSupport.buildChests(level, c, 12, 3, 42L);
    }

    private void checkRun(MinecraftServer server, long tickNanos, int run, Stage next) {
        jobTicks++;
        maxJobTick = Math.max(maxJobTick, tickNanos);
        if (run == 4 && jobTicks == 7 && ChestModule.hasJob(player.getUUID())) interfere();
        if (run == 10 && jobTicks == 4 && ChestModule.hasJob(player.getUUID())) {
            player.setPos(player.getX() + 60, player.getY(), player.getZ()); // walks away mid-job: the job must cancel cleanly
        }
        if (ChestModule.hasJob(player.getUUID())) {
            if (jobTicks > 20 * 120) fail("job did not finish in 2 minutes");
            return;
        }
        ProgressPayload p = last.get();
        if (run == 10) player.setPos(runCenter.getX() + 0.5, runCenter.getY(), runCenter.getZ() + 0.5);
        Map<String, Long> after = run >= 9
                ? StressSupport.countExact((ServerLevel) player.level(), StressSupport.positions(chests), player, runCenter)
                : run == 4
                ? StressSupport.countLive((ServerLevel) player.level(), positions, player, external)
                : StressSupport.count(chests, player);
        boolean conserved = before.equals(after);
        log("run " + run + ": state=" + (p == null ? "none" : p.state()) + " moved=" + (p == null ? 0 : p.itemsMoved())
                + " leftover=" + (p == null ? 0 : p.leftover()) + " ticks=" + jobTicks
                + " maxTickMs=" + String.format("%.2f", maxJobTick / 1e6)
                + " chestItemsLeft=" + StressSupport.chestItems(chests) + " conserved=" + conserved
                + " maxTypesPerShulker=" + StressSupport.maxTypesPerShulker(player)
                + (p == null ? "" : " chests=" + p.chests() + " shulkers=" + p.shulkers() + " mixed=" + p.mixed()));
        if (!conserved) fail("run " + run + ": items lost or duplicated\n before=" + before + "\n after=" + after);
        if (maxJobTick > MAX_TICK_NANOS) fail("run " + run + ": tick exceeded 50ms");
        if (p == null) fail("run " + run + ": no progress reported");
        if (StressSupport.chestItems(chests) != 0) {
            java.util.Map<String, Integer> byLayer = new java.util.TreeMap<>();
            for (Container c : chests) {
                if (c instanceof net.minecraft.world.level.block.entity.BlockEntity be && !c.isEmpty()) {
                    BlockPos bp = be.getBlockPos();
                    byLayer.merge("dy=" + (bp.getY() - player.blockPosition().getY()) + " dx>0=" + (bp.getX() > player.blockPosition().getX()) + " dz>0=" + (bp.getZ() > player.blockPosition().getZ()), 1, Integer::sum);
                }
            }
            log("non-empty chests by position: " + byLayer + " player=" + player.blockPosition());
        }
        if (p != null && p.itemsMoved() > 0 && (p.chests() < 1 || p.shulkers() < 1)) fail("run " + run + ": counters empty");
        if (p != null && run <= 2 && p.mixed()) fail("run " + run + ": reported mixed in PER_ITEM mode");
        if (p != null && run == 3 && !p.mixed()) fail("run 3: should report mixed items");
        if (run == 4) {
            log("run 4 (player/world interfered mid-job) conservation=" + conserved);
        }
        if (run == 1) {
            if (p.chests() < 300) fail("run 1: expected chests close to 432, got " + p.chests());
            if (p.state() != ProgressPayload.DONE) fail("run 1 should fit everything, state=" + p.state());
            if (StressSupport.chestItems(chests) != 0) fail("run 1: chests not empty");
            if (StressSupport.maxTypesPerShulker(player) != 1) fail("run 1: shulkers were mixed in PER_ITEM mode");
        }
        if (run == 2) {
            if (p.state() != ProgressPayload.NO_SPACE) fail("run 2 should run out of space, state=" + p.state());
            if (p.shulkers() != 2 || p.leftover() <= 0) fail("run 2: expected 2 shulkers and leftovers");
            if (StressSupport.maxTypesPerShulker(player) != 1) fail("run 2: mixing without mix flag");
        }
        if (run == 5) {
            long inBag = BackpackStress.itemsInShulkers(player);
            log("run 5: items inside backpack shulkers=" + inBag + " maxTypesInBagShulker=" + BackpackStress.maxTypesPerShulker(player));
            if (inBag <= 0) fail("run 5: backpack shulkers were not used");
            if (BackpackStress.maxTypesPerShulker(player) > 1) fail("run 5: a backpack shulker was mixed in PER_ITEM mode");
            if (p.shulkers() < 3) fail("run 5: expected inventory AND backpack shulkers, got " + p.shulkers());
            boolean clutter = BackpackStress.contents(player).stream().anyMatch(x -> x.is(net.minecraft.world.item.Items.IRON_INGOT) && x.getCount() == 5);
            if (!clutter) fail("run 5: the clutter stack inside the backpack changed");
        }
        if (run == 6) {
            long inBag = BackpackStress.itemsInShulkers(player);
            String mismatch = BackpackStress.menuMismatch(player);
            log("run 6: items inside backpack shulkers=" + inBag + " menuMismatch=" + mismatch);
            if (inBag <= 0) fail("run 6: backpack shulkers were not used while the backpack was open");
            if (mismatch != null) fail("run 6: open backpack menu out of sync: " + mismatch);
            player.closeContainer();
        }
        if (run == 7 || run == 8) {
            long inBag = BackpackStress.itemsInShulkers(player);
            log("run " + run + ": items inside hidden-row backpack shulkers=" + inBag + " shulkers=" + p.shulkers());
            if (inBag <= 0) fail("run " + run + ": shulkers in slots >54 were not found/used");
            if (p.shulkers() < 1) fail("run " + run + ": no shulker counted");
            if (run == 7 && BackpackStress.maxTypesPerShulker(player) > 1) fail("run 7: a backpack shulker was mixed in PER_ITEM mode");
            boolean clutter = BackpackStress.contents(player).stream().anyMatch(x -> x.is(net.minecraft.world.item.Items.IRON_INGOT) && x.getCount() == 5);
            if (!clutter) fail("run " + run + ": the clutter stack inside the backpack changed");
            if (run == 8) {
                String mm = BackpackStress.menuMismatch(player), cm = BackpackStress.serverContainerMismatch(player);
                if (mm != null) fail("run 8: open menu out of sync: " + mm);
                if (cm != null) fail("run 8: server container out of sync: " + cm);
                player.closeContainer();
            }
        }
        if (run == 9) checkHardCases(p);
        if (run >= 11) {
            if (maxJobTick > 25_000_000L) fail("run " + run + ": a tick took " + maxJobTick / 1e6 + " ms with empty shulkers in the backpack");
            if (run == 13) {
                String mm = BackpackStress.menuMismatch(player), cm = BackpackStress.serverContainerMismatch(player);
                if (mm != null || cm != null) fail("run 13: open backpack out of sync: " + mm + " / " + cm);
                player.closeContainer();
            }
        }
        if (run == 10) {
            if (p.state() != ProgressPayload.CANCELLED) fail("run 10: walking away should cancel the job, state=" + p.state());
        }
        if (run == 3 && p.state() != ProgressPayload.DONE) fail("run 3 (mixed, 30 shulkers) should fit, state=" + p.state());
        if (failed) {
            finish();
            return;
        }
        if (next == Stage.DONE) {
            finish();
            return;
        }
        stage = next;
        prepareRun(run + 1, run == 1 ? 2 : 30);
    }

    private static ItemStack emptyStack(int count, int max) {
        ItemStack s = new ItemStack(net.minecraft.world.item.Items.SHULKER_BOX, count);
        s.set(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE, max);
        return s;
    }

    /**
     * Runs 11-14, empty shulker boxes in the worn backpack as LumenStackableShulkers makes them (stacks of 16 and 64):
     * 11 closed, bag mixed stacks + singles; 12 closed, bag completely full (no free slot); 13 open; 14 inventory full of stacks too.
     */
    private void stackedBag(int run) {
        if (run == 13) player = BackpackStress.menuPlayer(server(), player);
        BackpackStress.setup(player, 0, false);
        var items = net.minecraft.core.NonNullList.<ItemStack>withSize(dev.lumenmc.backpacks.BackpackLayout.TOTAL, ItemStack.EMPTY);
        int storage = dev.lumenmc.backpacks.BackpackLayout.STORAGE_MAX - 1;
        for (int i = 0; i < storage; i++) {
            if (run == 12 || run == 14) {
                items.set(i, i % 9 == 0 ? new ItemStack(net.minecraft.world.item.Items.SHULKER_BOX)
                        : i % 9 == 1 ? new ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 64) : emptyStack(i % 2 == 0 ? 16 : 7, 16));
            } else if (i < 30) {
                items.set(i, i % 5 == 0 ? new ItemStack(net.minecraft.world.item.Items.SHULKER_BOX)
                        : emptyStack(i % 2 == 0 ? 64 : 9, i % 2 == 0 ? 64 : 16));
            }
        }
        items.set(storage, new ItemStack(net.minecraft.world.item.Items.IRON_INGOT, 5));
        ItemStack bag = dev.lumenmc.backpacks.ModItems.backpack();
        dev.lumenmc.backpacks.BackpackData.write(bag, items);
        dev.lumenmc.backpacks.WornBackpack.set(player, bag);
        if (run == 13 && !dev.lumenmc.backpacks.BackpackAccess.openWorn(player)) throw new IllegalStateException("could not open the worn backpack");
        var inv = player.getInventory();
        if (run == 14) {
            for (int i = 9; i < 36; i++) inv.setItem(i, i % 3 == 0 ? new ItemStack(net.minecraft.world.item.Items.SHULKER_BOX) : emptyStack(16, 16));
        } else if (run == 11 || run == 13) {
            inv.setItem(9, new ItemStack(net.minecraft.world.item.Items.SHULKER_BOX));
            inv.setItem(10, emptyStack(5, 16));
        }
    }

    private static ItemStack named(ItemStack s, String name) {
        s.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal(name));
        return s;
    }

    private static ItemStack boxWith(ItemStack box, ItemStack... inside) {
        java.util.List<ItemStack> l = new ArrayList<>(java.util.List.of(inside));
        box.set(net.minecraft.core.component.DataComponents.CONTAINER,
                net.minecraft.world.item.component.ItemContainerContents.fromItems(l));
        return box;
    }

    /** Run 9: named/coloured shulkers with content, a stack of 16 empty ones with 3 free slots, items with components, non-stackables, an ender chest. */
    private void hardCases() {
        ServerLevel level = (ServerLevel) player.level();
        BackpackStress.setup(player, 0, false);
        dev.lumenmc.backpacks.WornBackpack.set(player, ItemStack.EMPTY);
        var inv = player.getInventory();
        inv.clearContent();
        for (int i = 9; i < 36; i++) inv.setItem(i, new ItemStack(net.minecraft.world.item.Items.APPLE, 3));
        // a named, coloured shulker with mixed content (never accepts in PER_ITEM), one holding only stone, a stack of 16 empty ones
        inv.setItem(9, boxWith(named(new ItemStack(net.minecraft.world.item.Items.DYED_SHULKER_BOX.red()), "Mi caja"),
                new ItemStack(net.minecraft.world.item.Items.STONE, 10), new ItemStack(net.minecraft.world.item.Items.APPLE, 3)));
        inv.setItem(10, boxWith(named(new ItemStack(net.minecraft.world.item.Items.DYED_SHULKER_BOX.blue()), "Solo piedra"),
                new ItemStack(net.minecraft.world.item.Items.STONE, 20)));
        ItemStack stack16 = new ItemStack(net.minecraft.world.item.Items.SHULKER_BOX, 16);
        stack16.set(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE, 16);
        inv.setItem(11, stack16);
        for (int i = 12; i < 15; i++) inv.setItem(i, ItemStack.EMPTY); // only 3 free slots for peeled shulkers
        // chests: variants that must never be merged with each other
        int n = 0;
        for (Container c : chests) {
            if (n++ >= 60) break;
            ItemStack named = named(new ItemStack(net.minecraft.world.item.Items.STONE, 40), "Piedra A");
            ItemStack sword = new ItemStack(net.minecraft.world.item.Items.IRON_SWORD);
            sword.setDamageValue(1 + n % 7);
            ItemStack shulkerLike = new ItemStack(net.minecraft.world.item.Items.OAK_LOG, 64);
            if (c.getItem(20).isEmpty()) c.setItem(20, named);
            if (c.getItem(21).isEmpty()) c.setItem(21, sword);
            if (c.getItem(22).isEmpty()) c.setItem(22, shulkerLike);
            c.setChanged();
        }
        // ender chest next to the player with items in the player's own ender inventory: must stay untouched
        BlockPos c0 = player.blockPosition();
        player.getEnderChestInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.DIAMOND, 9));
        level.setBlock(c0.offset(2, 1, 0), net.minecraft.world.level.block.Blocks.ENDER_CHEST.defaultBlockState(), 2);
        // a placed shulker with stone inside: includePlacedShulkers is false, so it stays as it is
        level.setBlock(c0.offset(4, 1, 0), net.minecraft.world.level.block.Blocks.SHULKER_BOX.defaultBlockState(), 2);
        if (level.getBlockEntity(c0.offset(4, 1, 0)) instanceof Container placed) {
            placed.setItem(0, new ItemStack(net.minecraft.world.item.Items.STONE, 33));
        }
        hardPlaced = c0.offset(4, 1, 0);
    }

    private BlockPos hardPlaced;

    private void checkHardCases(ProgressPayload p) {
        var inv = player.getInventory();
        ItemStack red = inv.getItem(9), blue = inv.getItem(10);
        if (!ShulkerBinCheck.isNamed(red, "Mi caja")) fail("run 9: the named red shulker lost its name");
        if (!ShulkerBinCheck.isNamed(blue, "Solo piedra")) fail("run 9: the named blue shulker lost its name");
        if (!red.is(net.minecraft.world.item.Items.DYED_SHULKER_BOX.red()) || !blue.is(net.minecraft.world.item.Items.DYED_SHULKER_BOX.blue())) {
            fail("run 9: shulker colors changed");
        }
        long stoneInRed = ShulkerBinCheck.count(red, net.minecraft.world.item.Items.STONE);
        if (stoneInRed != 10) fail("run 9: the mixed shulker should stay as it was in PER_ITEM mode, stone=" + stoneInRed);
        if (player.getEnderChestInventory().getItem(0).getCount() != 9) fail("run 9: the ender chest inventory changed");
        if (((ServerLevel) player.level()).getBlockEntity(hardPlaced) instanceof Container placed
                && placed.getItem(0).getCount() != 33) fail("run 9: a placed shulker was emptied with includePlacedShulkers=false");
        long boxes = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (dev.lumenmc.inventory.chest.job.ShulkerBin.isShulker(s) || dev.lumenmc.inventory.chest.job.ShulkerBin.isStackedEmpty(s)) boxes += s.getCount();
        }
        if (boxes != 18) fail("run 9: shulker count changed, expected 2 named + 16 stacked = 18, got " + boxes);
        log("run 9: boxes=" + boxes + " leftover=" + p.leftover() + " state=" + p.state());
    }

    /** Things a player or the world can do while a job runs. None of them may lose or duplicate an item. */
    private void interfere() {
        ServerLevel level = (ServerLevel) player.level();
        int broken = 0;
        for (BlockPos pos : positions) {
            if (broken >= 40) break;
            if (level.getBlockEntity(pos) instanceof Container c && !c.isEmpty()) {
                level.destroyBlock(pos, true); // drops its contents; the stale block entity must not be read again
                broken++;
            }
        }
        var inv = player.getInventory();
        external.add(inv.removeItem(0, 1));           // player takes a shulker out of the inventory
        ItemStack s1 = inv.getItem(1);                // player empties another shulker (e.g. via Easy Shulker Boxes)
        if (s1.has(net.minecraft.core.component.DataComponents.CONTAINER)) {
            ItemStack taken = s1.copy();
            s1.remove(net.minecraft.core.component.DataComponents.CONTAINER);
            external.add(taken);
        }
        ItemStack s2 = inv.getItem(2);                // player adds an item to a third shulker
        if (dev.lumenmc.inventory.chest.job.ShulkerBin.isShulker(s2)) {
            java.util.List<ItemStack> items = new ArrayList<>(
                    s2.getOrDefault(net.minecraft.core.component.DataComponents.CONTAINER,
                            net.minecraft.world.item.component.ItemContainerContents.EMPTY).itemCopies().toList());
            while (items.size() < 27) items.add(ItemStack.EMPTY);
            int free = -1;
            for (int i = 0; i < items.size() && free < 0; i++) if (items.get(i).isEmpty()) free = i;
            if (free >= 0) { // never overwrite an existing stack: that would be the test destroying items
                items.set(free, new ItemStack(net.minecraft.world.item.Items.DIAMOND, 7));
                s2.set(net.minecraft.core.component.DataComponents.CONTAINER,
                        net.minecraft.world.item.component.ItemContainerContents.fromItems(items));
                before.merge("minecraft:diamond", 7L, Long::sum);
            }
        }
        log("interference: broke " + broken + " chests, removed 1 shulker, emptied 1, added 7 diamonds to 1");
    }

    private void fail(String msg) {
        failed = true;
        log("FAIL: " + msg);
    }

    private void log(String s) {
        log.add(s);
        System.out.println("[ServerStressTest] " + s);
    }

    private void finish() {
        stage = Stage.DONE;
        log(failed ? "RESULT: FAILED" : "RESULT: PASSED");
        try {
            Path out = FabricLoader.getInstance().getGameDir().resolve("../servertest-result.txt").normalize();
            Files.write(out, log);
        } catch (Exception ignored) {
        }
        System.out.flush();
        Runtime.getRuntime().halt(failed ? 1 : 0);
    }
}
