package dev.lumenmc.inventory.stash.gametest;

import dev.lumenmc.inventory.stash.StashModule;
import dev.lumenmc.inventory.stash.data.StashConfig;
import dev.lumenmc.inventory.stash.logic.StashService;
import dev.lumenmc.inventory.stash.net.StashResult;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

/**
 * Headless dedicated-server test (./gradlew runServerTest). Builds ~200 chests inside 28 blocks, a double chest and
 * a loot-table chest, runs stack and restock through the real handler and checks conservation, locked slots,
 * loot-table skipping and timing. Exits 0 on success, 1 on failure.
 */
public class ServerStressTest implements ModInitializer {
    private static final Item[] TYPES = {Items.STONE, Items.DIRT, Items.COBBLESTONE, Items.OAK_LOG, Items.SAND,
            Items.GRAVEL, Items.COAL, Items.IRON_INGOT, Items.DIAMOND, Items.BREAD, Items.OAK_PLANKS};

    private int ticks;
    private int stage;
    private ServerPlayer player;
    private ServerLevel level;
    private MinecraftServer server;
    private final List<BlockPos> chestPositions = new ArrayList<>();
    private BlockPos lootChest;
    private BlockPos doubleLeft;
    private BlockPos center;
    private BlockPos furnacePos;
    private String furnaceBefore;
    private Map<String, Long> before;
    private boolean failed;

    @Override
    public void onInitialize() {
        if (!"stash".equals(System.getProperty("lumeninventory.servertest"))) return;
        ServerTickEvents.END_SERVER_TICK.register(this::tick);
    }

    private void tick(MinecraftServer server) {
        ticks++;
        try {
            if (ticks == 40) setup(server);
            else if (stage == 1 && ticks == 45) stackRun();
            else if (stage == 2 && ticks == 70) restockRun();
            else if (stage == 3 && ticks == 85) bringBack();
            else if (stage == 4 && ticks == 90) fuzz();
            else if (stage == 5 && ticks == 95) shulkers();
            else if (stage == 6 && ticks == 100) {
                unloadTargets();
                borderChest();
                autoSwitchLoan();
                if (!new StackStorageCheck(level, player).run()) failed = true;
                if (!new AssignCheck(level, player).run()) failed = true;
                finish();
            }
        } catch (Throwable t) {
            t.printStackTrace();
            fail("exception " + t);
            finish();
        }
    }

    /**
     * A double chest whose other half lies in a chunk that is not loaded: finding containers must skip it and must not load that
     * chunk (loading it from the server thread while it is still being generated deadlocks the tick).
     */
    private void borderChest() {
        int cz = 1000 >> 4;
        int edge = -1;
        for (int cx = 1000 >> 4; cx < (1000 >> 4) + 40; cx++) {
            if (level.getChunkSource().getChunkNow(cx, cz) != null && level.getChunkSource().getChunkNow(cx + 1, cz) == null) {
                edge = cx;
                break;
            }
        }
        if (edge < 0) {
            log("borderChest: no loaded chunk next to an unloaded one, skipped");
            return;
        }
        int x = edge * 16 + 15;
        BlockPos at = new BlockPos(x, center.getY() + 1, 1000);
        var old = level.getBlockState(at); var oldUp = level.getBlockState(at.above());
        // written straight into the chunk: level.setBlock itself looks at the neighbour and would load it
        var chunk = level.getChunk(edge, cz);
        chunk.setBlockState(at.above(), Blocks.AIR.defaultBlockState(), 0);
        chunk.setBlockState(at, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH).setValue(ChestBlock.TYPE, ChestType.LEFT), 0);
        check(level.getChunkSource().getChunkNow(edge + 1, cz) == null, "placing the border chest loaded the neighbouring chunk (test setup)");
        player.setPos(x + 0.5, center.getY(), 1000.5);
        boolean seen = false;
        for (var f : dev.lumenmc.inventory.core.source.NearbyContainers.find(player, 8, StashConfig.get().containerTypes)) {
            if (f.pos().equals(at)) seen = true;
        }
        check(!seen, "a double chest with its other half in an unloaded chunk was used");
        check(level.getChunkSource().getChunkNow(edge + 1, cz) == null, "finding containers loaded the neighbouring chunk");
        chunk.setBlockState(at, old, 0);
        chunk.setBlockState(at.above(), oldUp, 0);
        player.setPos(center.getX() + 0.5, center.getY(), center.getZ() + 0.5);
    }

    private void setup(MinecraftServer server) {
        this.server = server;
        level = server.overworld();
        int x = 1000, z = 1000;
        level.setChunkForced(x >> 4, z >> 4, true);
        level.getChunk(x >> 4, z >> 4);
        center = new BlockPos(x, level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, x, z), z);
        player = FakePlayer.get(level);
        player.setPos(center.getX() + 0.5, center.getY(), center.getZ() + 0.5);

        int half = 28;
        for (int cx = (x - half - 2) >> 4; cx <= (x + half + 2) >> 4; cx++)
            for (int cz = (z - half - 2) >> 4; cz <= (z + half + 2) >> 4; cz++) {
                level.setChunkForced(cx, cz, true);
                level.getChunk(cx, cz);
            }
        Random rnd = new Random(7);
        for (int dx = -half + 1; dx < half; dx += 4)
            for (int dz = -half + 1; dz < half; dz += 4) {
                BlockPos pos = center.offset(dx, 1, dz);
                if (Math.abs(dx) < 2 && Math.abs(dz) < 2) continue;
                level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), 2);
                level.setBlock(pos, Blocks.CHEST.defaultBlockState(), 2);
                fill(pos, rnd);
                chestPositions.add(pos);
            }
        // double chest 3 blocks from the player
        doubleLeft = center.offset(3, 1, 0);
        BlockPos doubleRight = doubleLeft.east();
        level.setBlock(doubleLeft.above(), Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(doubleRight.above(), Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(doubleLeft, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH).setValue(ChestBlock.TYPE, ChestType.LEFT), 2);
        level.setBlock(doubleRight, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH).setValue(ChestBlock.TYPE, ChestType.RIGHT), 2);
        ((Container) level.getBlockEntity(doubleLeft)).setItem(0, new ItemStack(Items.STONE, 1));
        ((Container) level.getBlockEntity(doubleRight)).setItem(0, new ItemStack(Items.DIRT, 1));
        chestPositions.add(doubleLeft);
        chestPositions.add(doubleRight);
        // loot-table chest right next to the player: must never be touched
        lootChest = center.offset(0, 1, 2);
        level.setBlock(lootChest.above(), Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(lootChest, Blocks.CHEST.defaultBlockState(), 2);
        var lootBe = (net.minecraft.world.level.block.entity.ChestBlockEntity) level.getBlockEntity(lootChest);
        // items first: setItem/getItem on a loot chest would unpack (and clear) the loot table
        lootBe.setItem(0, new ItemStack(Items.STONE, 5)); // would be a stack target if not skipped
        lootBe.setLootTable(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE,
                net.minecraft.resources.Identifier.withDefaultNamespace("chests/simple_dungeon")), 1L);

        var inv = player.getInventory();
        inv.clearContent();
        for (int i = 9; i < 36; i++) inv.setItem(i, new ItemStack(TYPES[i % TYPES.length], 1 + rnd.nextInt(64)));
        inv.setItem(9, new ItemStack(Items.STONE, 40)); // locked
        inv.setItem(0, new ItemStack(Items.BREAD, 5)); // restock target
        inv.setItem(1, new ItemStack(Items.DIAMOND, 7)); // hotbar: not stacked by default
        before = count();
        log("setup: " + chestPositions.size() + " chests, items=" + total(before));
        stage = 1;
    }

    private void fill(BlockPos pos, Random rnd) {
        Container c = (Container) level.getBlockEntity(pos);
        int stacks = 2 + rnd.nextInt(4);
        for (int i = 0; i < stacks; i++)
            c.setItem(rnd.nextInt(c.getContainerSize()), new ItemStack(TYPES[rnd.nextInt(TYPES.length)], 1 + rnd.nextInt(64)));
    }

    private void stackRun() {
        long playerBefore = playerItems();
        long t0 = System.nanoTime();
        StashResult r = StashModule.handle(player, StashService.STACK, 1L << 9, "");
        long micros = (System.nanoTime() - t0) / 1000;
        log("stack: moved=" + r.itemsMoved() + " containers=" + r.containers() + " in " + micros + " us");
        check(r.itemsMoved() > 0, "stack moved nothing");
        check(playerBefore - playerItems() == r.itemsMoved(), "player lost " + (playerBefore - playerItems()) + " but result says " + r.itemsMoved());
        check(player.getInventory().getItem(9).getCount() == 40, "locked slot 9 was touched");
        check(player.getInventory().getItem(1).getCount() == 7, "hotbar slot was stacked despite stackHotbar=false");
        check(level.getBlockEntity(lootChest) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity lc && lc.getLootTable() != null, "loot chest was opened/modified");
        check(count().equals(before), "items not conserved after stack: " + diff(before, count()));
        check(micros < 50_000, "stack took too long: " + micros + " us");
        // one moved into the double chest must still sum properly
        stage = 2;
    }

    private void restockRun() {
        long breadBefore = player.getInventory().getItem(0).getCount();
        long t0 = System.nanoTime();
        StashResult r = StashModule.handle(player, StashService.RESTOCK, 0L, "");
        long micros = (System.nanoTime() - t0) / 1000;
        int bread = player.getInventory().getItem(0).getCount();
        log("restock: moved=" + r.itemsMoved() + " containers=" + r.containers() + " in " + micros + " us; bread " + breadBefore + " -> " + bread);
        check(r.itemsMoved() > 0, "restock moved nothing");
        check(bread > breadBefore, "bread was not restocked");
        check(count().equals(before), "items not conserved after restock: " + diff(before, count()));
        check(micros < 50_000, "restock took too long: " + micros + " us");
        stage = 3;
    }

    /** The reported bug: after a quick stack the inventory no longer holds those items, so restock must bring them back. */
    private void bringBack() {
        StashConfig cfg = StashConfig.get();
        cfg.cooldownTicks = 0;
        var inv = player.getInventory();

        // FILL (default): stack stone and dirt away, then restock returns them although none are carried any more
        cfg.restockMode = StashConfig.RestockMode.FILL;
        inv.clearContent();
        inv.setItem(12, new ItemStack(Items.STONE, 64));
        inv.setItem(13, new ItemStack(Items.DIRT, 64));
        Map<String, Long> snap = count();
        StashResult st = StashModule.handle(player, StashService.STACK, 0L, "");
        check(st.itemsMoved() > 0 && inv.getItem(12).isEmpty() && inv.getItem(13).isEmpty(), "bringBack: stack did not empty the slots");
        StashResult rs = StashModule.handle(player, StashService.RESTOCK, 0L, "");
        log("bringBack FILL: stacked=" + st.itemsMoved() + " restocked=" + rs.itemsMoved() + " found=" + rs.found());
        check(rs.itemsMoved() > 0, "FILL restock brought nothing back after a quick stack");
        check(countInv(Items.STONE) > 0 && countInv(Items.DIRT) > 0, "FILL restock did not return stone and dirt");
        check(count().equals(snap), "bringBack FILL: items not conserved: " + diff(snap, count()));
        checkStackLimits("bringBack FILL");

        // TOP_UP: nothing to top up -> message says so, not a generic "nothing"
        cfg.restockMode = StashConfig.RestockMode.TOP_UP;
        inv.clearContent();
        snap = count();
        rs = StashModule.handle(player, StashService.RESTOCK, 0L, "");
        check(rs.itemsMoved() == 0 && rs.found() > 0 && rs.messageKey().equals("lumenstashrange.nothing_restock"), "TOP_UP with empty inventory: wrong result " + rs.messageKey());
        check(count().equals(snap), "TOP_UP changed items");

        // TAKE_ALL leaves the requested free slots, never touches hotbar/armor/offhand
        cfg.restockMode = StashConfig.RestockMode.TAKE_ALL;
        cfg.restockKeepFreeSlots = 5;
        inv.clearContent();
        snap = count();
        rs = StashModule.handle(player, StashService.RESTOCK, 0L, "");
        int freeMain = 0;
        for (int i = 9; i < 36; i++) if (inv.getItem(i).isEmpty()) freeMain++;
        log("bringBack TAKE_ALL: moved=" + rs.itemsMoved() + " free main slots left=" + freeMain);
        check(rs.itemsMoved() > 0, "TAKE_ALL moved nothing");
        check(freeMain == 5, "TAKE_ALL did not keep exactly 5 slots free: " + freeMain);
        for (int i = 0; i < 9; i++) check(inv.getItem(i).isEmpty(), "TAKE_ALL put an item in hotbar slot " + i);
        for (int i = 36; i < inv.getContainerSize(); i++) check(inv.getItem(i).isEmpty(), "TAKE_ALL put an item in slot " + i);
        check(count().equals(snap), "TAKE_ALL: items not conserved: " + diff(snap, count()));
        checkStackLimits("bringBack TAKE_ALL");

        // out of range: a clear message instead of a generic one
        cfg.restockMode = StashConfig.RestockMode.FILL;
        cfg.restockKeepFreeSlots = 0;
        inv.clearContent();
        player.setPos(center.getX() + 0.5 + 4000, center.getY(), center.getZ() + 0.5);
        rs = StashModule.handle(player, StashService.RESTOCK, 0L, "");
        check(rs.found() == 0 && rs.messageKey().equals("lumenstashrange.no_containers"), "no containers: wrong result " + rs.messageKey());
        player.setPos(center.getX() + 0.5, center.getY(), center.getZ() + 0.5);

        // switches
        cfg.enabled = false;
        check(StashModule.handle(player, StashService.STACK, 0L, "") == null, "enabled=false did not refuse the request");
        cfg.enabled = true;
        cfg.disabledDimensions = new ArrayList<>(List.of("minecraft:overworld"));
        check(StashModule.handle(player, StashService.STACK, 0L, "") == null, "disabledDimensions did not refuse the request");
        cfg.disabledDimensions = new ArrayList<>();

        // operator command: set an option, check it applied and was clamped, then put it back
        int oldRange = cfg.range;
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "lumen stash set range 20");
        check(cfg.range == 20, "/stashrange set range 20 did not apply (range=" + cfg.range + ")");
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "lumen stash set restockMode top_up");
        check(cfg.restockMode == StashConfig.RestockMode.TOP_UP, "/stashrange set restockMode did not apply");
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "lumen stash set range 9999");
        check(cfg.range == cfg.maxRange, "/stashrange set range 9999 was not clamped to maxRange: " + cfg.range);
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "lumen stash set restockMode fill");
        cfg.range = oldRange;
        StashConfig.save();
        lockedStaysEmpty();
        commandsSwitch();
        brokenConfigIsKept();
        inv.clearContent();
        stage = 4;
    }

    /** A locked empty slot is reserved: Restock must not bring a new stack into it. */
    private void lockedStaysEmpty() {
        StashConfig cfg = StashConfig.get();
        var inv = player.getInventory();
        cfg.restockMode = StashConfig.RestockMode.TAKE_ALL;
        cfg.restockFillHotbar = true;
        inv.clearContent();
        Map<String, Long> snap = count();
        StashResult r = StashModule.handle(player, StashService.RESTOCK, 1L << 0 | 1L << 9 | 1L << 20, "");
        check(r.itemsMoved() > 0, "lockedStaysEmpty: nothing moved");
        for (int i : new int[]{0, 9, 20}) check(inv.getItem(i).isEmpty(), "restock filled locked empty slot " + i);
        check(count().equals(snap), "lockedStaysEmpty: items not conserved");
        cfg.restockMode = StashConfig.RestockMode.FILL;
        cfg.restockFillHotbar = false;
    }

    private boolean usable(String command) {
        var lumen = server.getCommands().getDispatcher().getRoot().getChild("lumen");
        var node = lumen == null ? null : lumen.getChild(command);
        return node != null && node.canUse(server.createCommandSourceStack());
    }

    private void run(String command) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    private void commandsSwitch() {
        run("lumen stash set commands false");
        check(!usable("quickstack") && !usable("restock"), "commands=false left /quickstack or /restock usable");
        run("lumen stash set commands true");
        check(usable("quickstack") && usable("restock"), "commands=true did not bring the commands back");
    }

    private void brokenConfigIsKept() {
        var file = dev.lumenmc.inventory.core.ConfigFiles.file("stashrange.json");
        try {
            String good = java.nio.file.Files.readString(file);
            java.nio.file.Files.writeString(file, "{ \"range\": ");
            run("lumen stash reload");
            run("lumen stash set range 20");
            check(java.nio.file.Files.readString(file).equals("{ \"range\": "), "a broken config was written over");
            java.nio.file.Files.writeString(file, good);
            run("lumen stash reload");
            StashConfig.get().cooldownTicks = 0;
        } catch (java.io.IOException e) {
            fail("brokenConfigIsKept: " + e);
        }
    }

    private long countInv(Item item) {
        long n = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++)
            if (player.getInventory().getItem(i).is(item)) n += player.getInventory().getItem(i).getCount();
        return n;
    }

    // ---- fuzz: many random operations, conservation + invariants checked after EVERY one ----

    private ItemStack randomStack(Random rnd) {
        int kind = rnd.nextInt(8);
        ItemStack s;
        switch (kind) {
            case 0 -> { s = new ItemStack(Items.DIAMOND_PICKAXE); s.setDamageValue(rnd.nextInt(100)); }
            case 1 -> s = new ItemStack(Items.ENDER_PEARL, 1 + rnd.nextInt(16));
            case 2 -> { s = new ItemStack(Items.BREAD, 1 + rnd.nextInt(64));
                s.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("named" + rnd.nextInt(2))); }
            case 3 -> { s = new ItemStack(Items.SHULKER_BOX);
                s.set(net.minecraft.core.component.DataComponents.CONTAINER,
                        net.minecraft.world.item.component.ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIAMOND, 1 + rnd.nextInt(60))))); }
            default -> s = new ItemStack(TYPES[rnd.nextInt(TYPES.length)], 1 + rnd.nextInt(64));
        }
        return s;
    }

    private void place(BlockPos pos, net.minecraft.world.level.block.state.BlockState state, Random rnd, int stacks, boolean full) {
        level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(pos, state, 2);
        Container c = (Container) level.getBlockEntity(pos);
        for (int i = 0; i < (full ? c.getContainerSize() : stacks); i++)
            c.setItem(full ? i : rnd.nextInt(c.getContainerSize()), randomStack(rnd));
        if (!chestPositions.contains(pos)) chestPositions.add(pos); // never list a position twice: count() would double it
    }

    private void fuzz() {
        // totals here are per item and components: filling shulkers is covered by shulkerFuzz. (The old repo only passed this because a
        // previous run had left shulkerExtract off in its config file.)
        StashConfig.get().shulkerExtract = false;
        StashConfig.get().cooldownTicks = 0;
        Random rnd = new Random(1234);
        place(center.offset(5, 1, 5), Blocks.CHEST.defaultBlockState(), rnd, 0, true);          // completely full chest
        place(center.offset(-5, 1, 5), Blocks.TRAPPED_CHEST.defaultBlockState(), rnd, 6, false);
        place(center.offset(5, 1, -5), Blocks.BARREL.defaultBlockState(), rnd, 6, false);
        place(center.offset(-5, 1, -5), Blocks.SHULKER_BOX.defaultBlockState(), rnd, 5, false);  // placed shulker
        place(center.offset(-8, 1, 0), Blocks.FURNACE.defaultBlockState(), rnd, 3, false);       // must be ignored
        BlockPos furnace = center.offset(-8, 1, 0);
        chestPositions.remove(furnace);
        furnacePos = furnace;
        furnaceBefore = furnaceSnapshot();
        // double chest whose RIGHT half has an unopened loot table: the whole pair must be left alone
        BlockPos dl = center.offset(0, 1, -6), dr = dl.east();
        level.setBlock(dl.above(), Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(dr.above(), Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(dl, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH).setValue(ChestBlock.TYPE, ChestType.LEFT), 2);
        level.setBlock(dr, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH).setValue(ChestBlock.TYPE, ChestType.RIGHT), 2);
        var left = (net.minecraft.world.level.block.entity.ChestBlockEntity) level.getBlockEntity(dl);
        var right = (net.minecraft.world.level.block.entity.ChestBlockEntity) level.getBlockEntity(dr);
        left.setItem(0, new ItemStack(Items.STONE, 3));
        right.setItem(0, new ItemStack(Items.DIRT, 3));
        right.setLootTable(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE,
                net.minecraft.resources.Identifier.withDefaultNamespace("chests/simple_dungeon")), 1L);

        var inv = player.getInventory();
        int ops = 300;
        long totalMicros = 0;
        for (int op = 0; op < ops && !failed; op++) {
            inv.clearContent();
            for (int i = 0; i < 36; i++) if (rnd.nextInt(3) > 0) inv.setItem(i, randomStack(rnd));
            if (rnd.nextBoolean()) inv.setItem(40, randomStack(rnd));
            Map<String, Long> b = count();
            String dumpB = dump();
            int mode = rnd.nextInt(2);
            long locked = rnd.nextLong() & ((1L << 36) - 1);
            String filter = rnd.nextInt(5) == 0 ? "minecraft:cobblestone" : "";
            long t0 = System.nanoTime();
            StashModule.handle(player, mode, locked, filter);
            totalMicros += (System.nanoTime() - t0) / 1000;
            Map<String, Long> a = count();
            if (!a.equals(b)) { log("BEFORE " + dumpB); log("AFTER  " + dump()); fail("op " + op + " mode " + mode + " changed item totals: " + diff(b, a) + " / " + diff(a, b)); break; }
            checkStackLimits("op " + op);
        }
        // per-slot lock check on a controlled case
        inv.clearContent();
        inv.setItem(12, new ItemStack(Items.STONE, 33));
        inv.setItem(13, new ItemStack(Items.STONE, 22));
        ((Container) level.getBlockEntity(doubleLeft)).setItem(1, new ItemStack(Items.STONE, 1));
        StashModule.handle(player, StashService.STACK, 1L << 12, "");
        check(inv.getItem(12).getCount() == 33 && inv.getItem(12).is(Items.STONE), "locked slot 12 changed");
        check(inv.getItem(13).isEmpty(), "unlocked stone was not stacked");

        // loot-table pair untouched, furnace untouched, no shulker inside the placed shulker
        check(right.getLootTable() != null, "loot table on double chest half was opened");
        check(left.getItem(0).getCount() == 3 && left.getItem(0).is(Items.STONE) && left.getItem(1).isEmpty(), "left half of the loot-table pair was modified");
        check(furnaceSnapshot().equals(furnaceBefore), "furnace was modified");
        for (BlockPos pos : chestPositions) {
            if (level.getBlockEntity(pos) instanceof net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity sb) {
                for (int i = 0; i < sb.getContainerSize(); i++)
                    check(!BuiltInRegistries.ITEM.getKey(sb.getItem(i).getItem()).getPath().endsWith("shulker_box"), "shulker box inside placed shulker box");
            }
        }
        log("fuzz: " + ops + " ops, avg " + (totalMicros / ops) + " us/op" + (failed ? " (FAILED)" : ", conservation held every time"));
        stage = 5;
    }

    private String furnaceSnapshot() {
        StringBuilder sb = new StringBuilder();
        if (level.getBlockEntity(furnacePos) instanceof Container fc)
            for (int i = 0; i < fc.getContainerSize(); i++) sb.append(fc.getItem(i)).append(';');
        return sb.toString();
    }

    private String dump() {
        StringBuilder sb = new StringBuilder("inv:");
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack st = player.getInventory().getItem(i);
            if (st.is(Items.ENDER_PEARL)) sb.append(" [").append(i).append("]=").append(st.getCount());
        }
        for (BlockPos pos : chestPositions) {
            if (level.getBlockEntity(pos) instanceof Container c) {
                StringBuilder cs = new StringBuilder();
                for (int i = 0; i < c.getContainerSize(); i++) if (c.getItem(i).is(Items.ENDER_PEARL)) cs.append(" [").append(i).append("]=").append(c.getItem(i).getCount());
                if (cs.length() > 0) sb.append(" | ").append(pos.toShortString()).append(cs);
            }
        }
        return sb.toString();
    }

    private void checkStackLimits(String where) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack st = player.getInventory().getItem(i);
            if (st.getCount() > st.getMaxStackSize()) { fail(where + ": player stack over limit " + st); return; }
        }
        for (BlockPos pos : chestPositions) {
            if (level.getBlockEntity(pos) instanceof Container c)
                for (int i = 0; i < c.getContainerSize(); i++)
                    if (c.getItem(i).getCount() > c.getItem(i).getMaxStackSize()) { fail(where + ": chest stack over limit at " + pos); return; }
        }
    }

    private static ItemStack box(net.minecraft.world.item.Item item, ItemStack... inside) {
        ItemStack b = new ItemStack(item);
        b.set(net.minecraft.core.component.DataComponents.CONTAINER,
                net.minecraft.world.item.component.ItemContainerContents.fromItems(java.util.List.of(inside)));
        return b;
    }

    private static long held(ItemStack box, Item item) {
        long n = 0;
        for (ItemStack s : dev.lumenmc.inventory.stash.logic.ShulkerOps.read(box)) if (s.is(item)) n += s.getCount();
        return n;
    }

    /** Shulker-aware quick stack in an isolated spot: insert into container shulkers (never extract), skip uniform. */
    private void shulkers() {
        int x = 2000, z = 2000;
        level.setChunkForced(x >> 4, z >> 4, true);
        level.getChunk(x >> 4, z >> 4);
        BlockPos pos = new BlockPos(x, level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, x, z) + 1, z);
        level.setBlock(pos, Blocks.CHEST.defaultBlockState(), 2);
        Container chest = (Container) level.getBlockEntity(pos);
        player.setPos(x + 0.5, pos.getY(), z + 3.5);
        player.getInventory().clearContent();
        StashConfig cfg = StashConfig.get();
        cfg.cooldownTicks = 0;
        cfg.shulkerExtract = true;
        cfg.shulkerSkipUniformFull = true;
        ItemStack[] sand = new ItemStack[27];
        java.util.Arrays.fill(sand, new ItemStack(Items.SAND, 64));
        chest.setItem(0, new ItemStack(Items.COBBLESTONE, 10));
        chest.setItem(1, box(Items.DYED_SHULKER_BOX.red(), new ItemStack(Items.IRON_INGOT, 5)));
        chest.setItem(2, new ItemStack(Items.SAND, 1));
        chest.setItem(3, new ItemStack(Items.GOLD_INGOT, 1));
        chest.setItem(4, box(Items.DYED_SHULKER_BOX.blue(), new ItemStack(Items.GOLD_INGOT, 3))); // already in the container: stays
        player.getInventory().setItem(9, box(Items.SHULKER_BOX, new ItemStack(Items.COBBLESTONE, 40), new ItemStack(Items.DIRT, 3)));
        player.getInventory().setItem(10, box(Items.SHULKER_BOX, sand));
        player.getInventory().setItem(11, new ItemStack(Items.IRON_INGOT, 7));
        player.getInventory().setItem(12, new ItemStack(Items.EMERALD, 2));
        StashModule.handle(player, StashService.STACK, 0L, "");
        long cobble = 0;
        for (int i = 0; i < chest.getContainerSize(); i++) if (chest.getItem(i).is(Items.COBBLESTONE)) cobble += chest.getItem(i).getCount();
        check(cobble == 10, "a player shulker was emptied into the chest, chest has " + cobble);
        check(held(player.getInventory().getItem(9), Items.COBBLESTONE) == 40 && held(player.getInventory().getItem(9), Items.DIRT) == 3, "player shulker contents changed");
        check(held(player.getInventory().getItem(10), Items.SAND) == 27 * 64, "uniform shulker was touched");
        check(held(chest.getItem(1), Items.IRON_INGOT) == 12, "iron should be inside the chest shulker: " + held(chest.getItem(1), Items.IRON_INGOT));
        check(player.getInventory().getItem(12).is(Items.EMERALD), "unmatched emerald should stay");
        check(held(chest.getItem(4), Items.GOLD_INGOT) == 3, "a container shulker was emptied by a quick stack");
        log("shulker stack ok");
        shulkerFuzz(pos);
        taggedItems();
        stage = 6;
    }

    private static ItemStack tagged(Item base, String key, String value) {
        ItemStack s = new ItemStack(base);
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putString(key, value);
        s.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(tag));
        s.set(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE, 1);
        return s;
    }

    /** LumenBackpacks / LumenMirror items are vanilla items with custom_data: never mixed up with the base item. */
    private void taggedItems() {
        int x = 3000, z = 3000;
        level.setChunkForced(x >> 4, z >> 4, true);
        level.getChunk(x >> 4, z >> 4);
        BlockPos pos = new BlockPos(x, level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, x, z) + 1, z);
        level.setBlock(pos, Blocks.CHEST.defaultBlockState(), 2);
        Container chest = (Container) level.getBlockEntity(pos);
        player.setPos(x + 0.5, pos.getY(), z + 3.5);
        var inv = player.getInventory();
        StashConfig cfg = StashConfig.get();
        cfg.cooldownTicks = 0;
        cfg.restockMode = StashConfig.RestockMode.FILL;
        ItemStack backpack = tagged(Items.CHEST, "lumenbackpacks", "backpack");
        ItemStack power = tagged(Items.COMPASS, "lumenbackpacks", "power_magnet");
        ItemStack mirror = tagged(Items.ECHO_SHARD, "lumenmirror", "magic_mirror");

        // stack: base item in the chest does not attract the marked one, and the other way round
        inv.clearContent();
        chest.setItem(0, new ItemStack(Items.CHEST, 1));
        chest.setItem(1, new ItemStack(Items.COMPASS, 1));
        chest.setItem(2, mirror.copy());
        inv.setItem(9, backpack.copy());
        inv.setItem(10, power.copy());
        inv.setItem(11, new ItemStack(Items.ECHO_SHARD, 5));
        StashModule.handle(player, StashService.STACK, 0L, "");
        check(ItemStack.matches(inv.getItem(9), backpack), "a backpack was stacked with plain chests");
        check(ItemStack.matches(inv.getItem(10), power), "a power item was stacked with plain compasses");
        check(inv.getItem(11).getCount() == 5, "plain echo shards were stacked with a magic mirror");
        // mirrors, power items and backpacks never move, even next to another one
        inv.setItem(12, mirror.copy());
        chest.setItem(3, backpack.copy());
        StashModule.handle(player, StashService.STACK, 0L, "");
        check(ItemStack.matches(inv.getItem(12), mirror), "a quick stack moved a mirror");
        check(ItemStack.matches(inv.getItem(9), backpack), "a backpack was stacked with another backpack");

        // restock FILL: carrying marked items does not bring their base items
        StashService.forget(player.getUUID());
        chest.clearContent();
        chest.setItem(0, new ItemStack(Items.CHEST, 3));
        chest.setItem(1, new ItemStack(Items.COMPASS, 1));
        chest.setItem(2, new ItemStack(Items.ECHO_SHARD, 4));
        inv.clearContent();
        inv.setItem(9, backpack.copy());
        inv.setItem(10, power.copy());
        inv.setItem(11, mirror.copy());
        StashResult r = StashModule.handle(player, StashService.RESTOCK, 0L, "");
        check(r.itemsMoved() == 0, "restock brought base items because of marked ones: " + r.itemsMoved());

        // TAKE_ALL leaves backpacks where they are
        cfg.restockMode = StashConfig.RestockMode.TAKE_ALL;
        chest.clearContent();
        chest.setItem(0, backpack.copy());
        inv.clearContent();
        StashModule.handle(player, StashService.RESTOCK, 0L, "");
        check(ItemStack.matches(chest.getItem(0), backpack), "TAKE_ALL took a backpack");
        cfg.restockMode = StashConfig.RestockMode.FILL;

        // unload: a backpack inside a full shulker stays inside
        ItemStack[] full = new ItemStack[27];
        java.util.Arrays.fill(full, new ItemStack(Items.STONE, 64));
        full[0] = backpack.copy();
        chest.clearContent();
        inv.clearContent();
        inv.setItem(9, box(Items.SHULKER_BOX, full));
        player.containerMenu = net.minecraft.world.inventory.ChestMenu.threeRows(900, inv, chest);
        StashModule.unload(player, 0L);
        boolean inChest = false;
        for (int i = 0; i < chest.getContainerSize(); i++) inChest |= ItemStack.matches(chest.getItem(i), backpack);
        check(!inChest && held(inv.getItem(9), Items.CHEST) == 1, "unload moved a backpack");
        check(held(inv.getItem(9), Items.STONE) == 0, "unload did not move the rest");
        log("tagged items checked");
    }

    private static long inner(List<Container> boxes, Container inv) {
        long n = 0;
        List<ItemStack> all = new java.util.ArrayList<>();
        for (Container c : boxes) for (int i = 0; i < c.getContainerSize(); i++) all.add(c.getItem(i));
        for (int i = 0; i < inv.getContainerSize(); i++) all.add(inv.getItem(i));
        for (ItemStack s : all)
            if (dev.lumenmc.inventory.stash.logic.ShulkerOps.isShulker(s))
                for (ItemStack in : dev.lumenmc.inventory.stash.logic.ShulkerOps.read(s)) n += in.getCount();
        return n;
    }

    private static void deep(Map<String, Long> m, ItemStack s) {
        if (s.isEmpty()) return;
        if (dev.lumenmc.inventory.core.Shulkers.isShulkerItem(s)) {
            ItemStack bare = s.copy();
            bare.remove(net.minecraft.core.component.DataComponents.CONTAINER);
            // empty boxes stack (LumenStackableShulkers): a stack is that many boxes
            m.merge("BOX " + s.getItem() + "#" + bare.getComponentsPatch().hashCode(), (long) s.getCount(), Long::sum);
            for (ItemStack in : dev.lumenmc.inventory.stash.logic.ShulkerOps.read(s)) deep(m, in);
        } else {
            m.merge(s.getItem() + "#" + s.getComponentsPatch().hashCode(), (long) s.getCount(), Long::sum);
        }
    }

    private ItemStack fuzzBox(Random rnd, Item[] types) {
        ItemStack[] inner = new ItemStack[27];
        java.util.Arrays.fill(inner, ItemStack.EMPTY);
        int kind = rnd.nextInt(4);
        if (kind == 1) {
            Item it = types[rnd.nextInt(types.length)];
            for (int i = 0; i < 27; i++) inner[i] = new ItemStack(it, it.getDefaultMaxStackSize());
        } else if (kind >= 2) {
            for (int i = 0; i < 27; i++)
                if (rnd.nextInt(3) == 0) { Item it = types[rnd.nextInt(types.length)]; inner[i] = new ItemStack(it, 1 + rnd.nextInt(it.getDefaultMaxStackSize())); }
        }
        return box(Items.SHULKER_BOX, inner);
    }

    /** Random quick stacks over a chest, a barrel and a double chest, shulkers everywhere: totals incl. contents conserved. */
    private void shulkerFuzz(BlockPos base) {
        Item[] types = {Items.COBBLESTONE, Items.DIRT, Items.SAND, Items.IRON_INGOT, Items.GOLD_INGOT, Items.BREAD};
        BlockPos barrelPos = base.offset(3, 0, 0), dl = base.offset(-4, 0, 0), dr = dl.east().east();
        level.setBlock(barrelPos, Blocks.BARREL.defaultBlockState(), 2);
        level.setBlock(dl, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH).setValue(ChestBlock.TYPE, ChestType.LEFT), 2);
        level.setBlock(dl.east(), Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH).setValue(ChestBlock.TYPE, ChestType.RIGHT), 2);
        List<Container> boxes = List.of((Container) level.getBlockEntity(base), (Container) level.getBlockEntity(barrelPos),
                (Container) level.getBlockEntity(dl), (Container) level.getBlockEntity(dl.east()));
        StashConfig cfg = StashConfig.get();
        cfg.cooldownTicks = 0;
        Random rnd = new Random(77);
        var inv = player.getInventory();
        int runs = 300, changed = 0;
        for (int n = 0; n < runs && !failed; n++) {
            cfg.shulkerExtract = rnd.nextBoolean();
            cfg.shulkerSkipUniformFull = rnd.nextBoolean();
            for (Container c : boxes)
                for (int i = 0; i < c.getContainerSize(); i++) {
                    int r = rnd.nextInt(10);
                    c.setItem(i, r < 3 ? new ItemStack(types[rnd.nextInt(types.length)], 1 + rnd.nextInt(30)) : r == 3 ? fuzzBox(rnd, types) : ItemStack.EMPTY);
                }
            inv.clearContent();
            for (int i = 0; i < 36; i++) {
                int r = rnd.nextInt(10);
                if (r < 3) inv.setItem(i, new ItemStack(types[rnd.nextInt(types.length)], 1 + rnd.nextInt(30)));
                else if (r == 3) inv.setItem(i, fuzzBox(rnd, types));
            }
            Map<String, Long> before = new java.util.TreeMap<>();
            for (Container c : boxes) for (int i = 0; i < c.getContainerSize(); i++) deep(before, c.getItem(i));
            for (int i = 0; i < inv.getContainerSize(); i++) deep(before, inv.getItem(i));
            String pre = layout(boxes, inv);
            long innerBefore = inner(boxes, inv);
            StashModule.handle(player, StashService.STACK, rnd.nextLong() & ((1L << 36) - 1), "");
            Map<String, Long> after = new java.util.TreeMap<>();
            for (Container c : boxes) for (int i = 0; i < c.getContainerSize(); i++) deep(after, c.getItem(i));
            for (int i = 0; i < inv.getContainerSize(); i++) deep(after, inv.getItem(i));
            check(after.equals(before), "shulker fuzz lost/duplicated items at run " + n + " extract=" + cfg.shulkerExtract);
            check(inner(boxes, inv) >= innerBefore, "a quick stack emptied a shulker at run " + n);
            if (!layout(boxes, inv).equals(pre)) changed++;
            for (Container c : boxes) for (int i = 0; i < c.getContainerSize(); i++) checkBoxLimits(c.getItem(i), n);
            for (int i = 0; i < 36; i++) checkBoxLimits(inv.getItem(i), n);
        }
        // unload button: a chest menu over the real container, random locks and a random blacklist
        int unloaded = 0;
        for (int n = 0; n < 150 && !failed; n++) {
            Container c = boxes.get(rnd.nextInt(boxes.size()));
            for (int i = 0; i < c.getContainerSize(); i++) {
                int r = rnd.nextInt(10);
                c.setItem(i, r < 4 ? new ItemStack(types[rnd.nextInt(types.length)], 1 + rnd.nextInt(60)) : ItemStack.EMPTY);
            }
            inv.clearContent();
            for (int i = 0; i < 36; i++) {
                ItemStack[] full = new ItemStack[27];
                Item it = types[rnd.nextInt(types.length)];
                for (int k = 0; k < 27; k++) full[k] = new ItemStack(it, it.getDefaultMaxStackSize());
                if (rnd.nextInt(4) == 0) inv.setItem(i, box(Items.SHULKER_BOX, full));
                else if (rnd.nextInt(4) == 0) inv.setItem(i, fuzzBox(rnd, types));
            }
            cfg.blacklist = rnd.nextBoolean() ? new java.util.ArrayList<>(List.of("minecraft:dirt")) : new java.util.ArrayList<>();
            Map<String, Long> before = new java.util.TreeMap<>();
            for (Container k : boxes) for (int i = 0; i < k.getContainerSize(); i++) deep(before, k.getItem(i));
            for (int i = 0; i < inv.getContainerSize(); i++) deep(before, inv.getItem(i));
            String pre = layout(boxes, inv);
            player.containerMenu = net.minecraft.world.inventory.ChestMenu.threeRows(300 + n, inv, c);
            long locked = rnd.nextLong() & ((1L << 36) - 1);
            StashModule.unload(player, locked);
            Map<String, Long> after = new java.util.TreeMap<>();
            for (Container k : boxes) for (int i = 0; i < k.getContainerSize(); i++) deep(after, k.getItem(i));
            for (int i = 0; i < inv.getContainerSize(); i++) deep(after, inv.getItem(i));
            check(after.equals(before), "unload lost/duplicated items at run " + n);
            if (!layout(boxes, inv).equals(pre)) unloaded++;
            for (int i = 0; i < 36; i++) checkBoxLimits(inv.getItem(i), n);
        }
        cfg.blacklist = new java.util.ArrayList<>();
        check(unloaded > 30, "unload fuzz barely exercised: " + unloaded);
        log("unload fuzz ok (" + unloaded + " effective)");
        cfg.shulkerExtract = false;
        log("shulker fuzz ok (" + runs + " runs, state changed in " + changed + ")");
        check(changed > 100, "shulker fuzz barely exercised: " + changed);
    }

    private static String layout(List<Container> boxes, net.minecraft.world.entity.player.Inventory inv) {
        StringBuilder sb = new StringBuilder();
        for (Container c : boxes) for (int i = 0; i < c.getContainerSize(); i++) sb.append(slotText(c.getItem(i))).append(';');
        for (int i = 0; i < inv.getContainerSize(); i++) sb.append(slotText(inv.getItem(i))).append(';');
        return sb.toString();
    }

    private static String slotText(ItemStack s) {
        if (!dev.lumenmc.inventory.stash.logic.ShulkerOps.isShulker(s)) return s.getCount() + "x" + s.getItem();
        StringBuilder sb = new StringBuilder("[");
        for (ItemStack in : dev.lumenmc.inventory.stash.logic.ShulkerOps.read(s)) sb.append(in.getCount()).append('x').append(in.getItem()).append(',');
        return sb.append(']').toString();
    }

    private void checkBoxLimits(ItemStack s, int run) {
        if (!dev.lumenmc.inventory.stash.logic.ShulkerOps.isShulker(s)) return;
        for (ItemStack in : dev.lumenmc.inventory.stash.logic.ShulkerOps.read(s)) {
            check(!dev.lumenmc.inventory.stash.logic.ShulkerOps.isShulker(in), "shulker inside shulker at run " + run);
            check(in.getCount() <= in.getMaxStackSize(), "inner stack over max at run " + run);
        }
    }

    private static ItemStack fullBox() {
        ItemStack[] full = new ItemStack[27];
        java.util.Arrays.fill(full, new ItemStack(Items.STONE, 64));
        return box(Items.SHULKER_BOX, full);
    }

    /** Unload one full shulker of slot 9 into the open window; true when something left it. */
    private boolean unloads(net.minecraft.world.inventory.AbstractContainerMenu menu) {
        var inv = player.getInventory();
        inv.clearContent();
        inv.setItem(9, fullBox());
        player.containerMenu = menu;
        StashModule.unload(player, 0L);
        player.containerMenu = player.inventoryMenu;
        return held(inv.getItem(9), Items.STONE) < 27 * 64;
    }

    /** The unload button works on placed chests, barrels and shulker boxes, never on an ender chest or a backpack. */
    private void unloadTargets() {
        StashConfig.get().cooldownTicks = 0;
        var inv = player.getInventory();
        BlockPos barrel = center.offset(0, 6, 0), shulker = center.offset(2, 6, 0);
        level.setBlock(barrel, Blocks.BARREL.defaultBlockState(), 2);
        level.setBlock(shulker, Blocks.SHULKER_BOX.defaultBlockState(), 2);
        player.setPos(barrel.getX() + 0.5, barrel.getY(), barrel.getZ() + 1.5);
        nextTick();
        check(unloads(net.minecraft.world.inventory.ChestMenu.threeRows(701, inv, (Container) level.getBlockEntity(barrel))), "unload into a barrel");
        nextTick();
        check(unloads(new net.minecraft.world.inventory.ShulkerBoxMenu(702, inv, (Container) level.getBlockEntity(shulker))),
                "unload into a placed shulker box");
        nextTick();
        player.getEnderChestInventory().clearContent();
        check(!unloads(net.minecraft.world.inventory.ChestMenu.threeRows(703, inv, player.getEnderChestInventory()))
                && player.getEnderChestInventory().isEmpty(), "unload must not work on an ender chest");
        nextTick();
        check(!unloads(net.minecraft.world.inventory.ChestMenu.threeRows(704, inv, new net.minecraft.world.SimpleContainer(27))),
                "unload must not work on a virtual chest window");
        nextTick();
        ItemStack bag = dev.lumenmc.backpacks.ModItems.backpack();
        dev.lumenmc.backpacks.WornBackpack.set(player, bag);
        var c = new dev.lumenmc.backpacks.StackContainer(bag, dev.lumenmc.backpacks.BackpackLayout.TOTAL,
                dev.lumenmc.backpacks.BackpackData::read, dev.lumenmc.backpacks.BackpackData::write, () -> {});
        var data = new dev.lumenmc.backpacks.OpenData(27, true, true, -1, true, dev.lumenmc.backpacks.LumenBackpacks.id("forest"), "", false);
        check(!unloads(new dev.lumenmc.backpacks.BackpackMenu(705, inv, data, c, new dev.lumenmc.backpacks.BackpackRef.Worn())),
                "unload must not work on a backpack");
        dev.lumenmc.backpacks.WornBackpack.set(player, ItemStack.EMPTY);
        log("unload targets ok");
    }

    /** Each step is its own action: no cooldown carried over (the server tick does not advance inside this check). */
    private void nextTick() {
        StashModule.forgetCooldown(player.getUUID());
    }

    /** Quick stack with the hotbar included while AutoSwitch has a tool on loan: the tool is not stacked away. */
    private void autoSwitchLoan() {
        StashConfig cfg = StashConfig.get();
        boolean hotbar = cfg.stackHotbar;
        cfg.stackHotbar = true;
        BlockPos pos = center.offset(0, 8, 0);
        level.setBlock(pos, Blocks.CHEST.defaultBlockState(), 2);
        Container chest = (Container) level.getBlockEntity(pos);
        chest.setItem(0, new ItemStack(Items.IRON_PICKAXE));
        chest.setItem(1, new ItemStack(Items.DIRT, 1));
        player.setPos(pos.getX() + 0.5, pos.getY() - 1, pos.getZ() + 1.5);
        var inv = player.getInventory();
        inv.clearContent();
        ItemStack bag = dev.lumenmc.inventory.gametest.Loan.wear(player, ItemStack.EMPTY);
        inv.setItem(0, new ItemStack(Items.DIRT, 10));
        check(dev.lumenmc.inventory.gametest.Loan.borrow(player), "autoswitch did not lend the pickaxe");
        nextTick();
        StashModule.handle(player, StashService.STACK, 0L, "");
        check(dev.lumenmc.inventory.gametest.Loan.returned(bag), "quick stack did not give the borrowed pickaxe back first");
        int picks = 0;
        for (int i = 0; i < chest.getContainerSize(); i++) if (chest.getItem(i).is(Items.IRON_PICKAXE)) picks++;
        check(picks == 1 && inv.countItem(Items.IRON_PICKAXE) == 0, "quick stack moved or copied the borrowed pickaxe: " + picks);
        cfg.stackHotbar = hotbar;
        dev.lumenmc.inventory.gametest.Loan.end(player);
        log("autoswitch loan ok");
    }

    private void finish() {
        log(failed ? "FAILED" : "ALL CHECKS PASSED");
        Runtime.getRuntime().halt(failed ? 1 : 0);
    }

    private long playerItems() {
        long n = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) n += player.getInventory().getItem(i).getCount();
        return n;
    }

    private Map<String, Long> count() {
        Map<String, Long> m = new TreeMap<>();
        for (BlockPos pos : chestPositions) { // not lootChest: reading it would unpack its loot table
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof Container c) for (int i = 0; i < c.getContainerSize(); i++) add(m, c.getItem(i));
        }
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) add(m, player.getInventory().getItem(i));
        return m;
    }

    private static void add(Map<String, Long> m, ItemStack s) {
        if (!s.isEmpty()) m.merge(BuiltInRegistries.ITEM.getKey(s.getItem()) + "|" + s.getComponentsPatch(), (long) s.getCount(), Long::sum);
    }

    private static long total(Map<String, Long> m) {
        return m.values().stream().mapToLong(Long::longValue).sum();
    }

    private static String diff(Map<String, Long> a, Map<String, Long> b) {
        StringBuilder sb = new StringBuilder();
        for (String k : a.keySet()) if (!a.get(k).equals(b.get(k))) sb.append(k).append(' ').append(a.get(k)).append("->").append(b.get(k)).append("; ");
        return sb.toString();
    }

    private void check(boolean ok, String msg) {
        if (!ok) fail(msg);
    }

    private void fail(String msg) {
        failed = true;
        log("CHECK FAILED: " + msg);
    }

    private static void log(String s) {
        System.out.println("[StashRangeTest] " + s);
    }
}
