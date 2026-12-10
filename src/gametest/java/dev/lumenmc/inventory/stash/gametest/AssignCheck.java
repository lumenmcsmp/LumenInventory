package dev.lumenmc.inventory.stash.gametest;

import dev.lumenmc.backpacks.BackpackData;
import dev.lumenmc.backpacks.ModItems;
import dev.lumenmc.backpacks.WornBackpack;
import dev.lumenmc.inventory.api.AssignmentResult;
import dev.lumenmc.inventory.api.ChestAssignment;
import dev.lumenmc.inventory.api.ChestAssignments;
import dev.lumenmc.inventory.api.ChestState;
import dev.lumenmc.inventory.core.Shulkers;
import dev.lumenmc.inventory.stash.StashModule;
import dev.lumenmc.inventory.stash.StashPrefs;
import dev.lumenmc.inventory.stash.assign.AssignSync;
import dev.lumenmc.inventory.stash.assign.Assignments;
import dev.lumenmc.inventory.stash.assign.Assignments.Op;
import dev.lumenmc.inventory.stash.assign.Assignments.Status;
import dev.lumenmc.inventory.stash.data.StashConfig;
import dev.lumenmc.inventory.stash.logic.StashService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

/** Chest assignments: routing, scopes, identity, permissions, persistence, commands, API and a conservation fuzz. */
final class AssignCheck {
    private final ServerLevel level;
    private final ServerPlayer player;
    private final MinecraftServer server;
    private boolean ok = true;
    private BlockPos base;

    AssignCheck(ServerLevel level, ServerPlayer player) {
        this.level = level;
        this.player = player;
        this.server = level.getServer();
    }

    boolean run() {
        int x = 7000, z = 7000;
        for (int cx = (x >> 4) - 2; cx <= (x >> 4) + 2; cx++)
            for (int cz = (z >> 4) - 2; cz <= (z >> 4) + 2; cz++) {
                level.setChunkForced(cx, cz, true);
                level.getChunk(cx, cz);
            }
        base = new BlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) + 1, z);
        stand();
        player.containerMenu = player.inventoryMenu;
        StashConfig cfg = StashConfig.get();
        cfg.cooldownTicks = 0;
        cfg.stackHotbar = false;
        cfg.blacklist = new ArrayList<>();
        cfg.assignments = true;
        StashPrefs.setClient(player.getUUID(), null);

        routing();
        identity();
        permissions();
        commands();
        api();
        brokenFile();
        fuzz();

        wipe();
        player.getInventory().clearContent();
        WornBackpack.set(player, ItemStack.EMPTY);
        log(ok ? "all passed" : "FAILED");
        return ok;
    }

    private void stand() {
        player.setPos(base.getX() + 0.5, base.getY(), base.getZ() + 3.5);
    }

    private Container place(BlockPos pos, BlockState state) {
        level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(pos, state, 2);
        Container c = (Container) level.getBlockEntity(pos);
        c.clearContent();
        return c;
    }

    private Container chest(BlockPos pos) {
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        return place(pos, Blocks.CHEST.defaultBlockState());
    }

    private void remove(BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof Container c) c.clearContent();
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
    }

    private void wipe() {
        Assignments.refresh(server).chests().clear();
        Assignments.store(server).save();
    }

    /** One edit, outside the rate limit. */
    private Status edit(BlockPos pos, boolean global, Op op, String value) {
        Assignments.forget(player.getUUID());
        return Assignments.edit(player, pos, global, op, value);
    }

    private void stack() {
        StashModule.forgetCooldown(player.getUUID());
        StashModule.handle(player, StashService.STACK, 0L, "");
    }

    private static int count(Container c, Item item) {
        int n = 0;
        for (int i = 0; i < c.getContainerSize(); i++) {
            ItemStack s = c.getItem(i);
            if (s.is(item)) n += s.getCount();
            else if (Shulkers.isShulker(s)) for (ItemStack in : Shulkers.read(s)) if (in.is(item)) n += in.getCount();
        }
        return n;
    }

    private void routing() {
        wipe();
        BlockPos a = base, b = base.offset(3, 0, 0), far = base.offset(0, 0, 40);
        Container near = chest(a), other = chest(b), away = chest(far);
        near.setItem(0, new ItemStack(Items.IRON_INGOT, 1));
        var inv = player.getInventory();
        inv.clearContent();

        // assigned: only to its chest, even though another one holds it, and even though the target is empty
        check(edit(b, true, Op.ADD, "iron_ingot") == Status.OK, "assign failed");
        inv.setItem(9, new ItemStack(Items.IRON_INGOT, 20));
        stack();
        check(count(other, Items.IRON_INGOT) == 20 && count(near, Items.IRON_INGOT) == 1, "assigned item did not go to its chest only");

        // full: it stays
        for (int i = 0; i < other.getContainerSize(); i++) other.setItem(i, new ItemStack(Items.DIRT, 64));
        inv.setItem(9, new ItemStack(Items.IRON_INGOT, 20));
        stack();
        check(inv.getItem(9).getCount() == 20 && count(near, Items.IRON_INGOT) == 1, "item of a full chest went elsewhere");

        // out of range: it stays, also from the backpack and from a box in it
        wipe();
        player.setPos(far.getX() + 0.5, far.getY(), far.getZ() + 3.5);
        check(edit(far, true, Op.ADD, "iron_ingot") == Status.OK, "assign far");
        player.setPos(base.getX() + 0.5, base.getY(), base.getZ() - 5.5);
        int range = StashConfig.get().range;
        StashConfig.get().range = 16;
        ItemStack bag = ModItems.backpack();
        List<ItemStack> in = BackpackData.read(bag);
        in.set(0, new ItemStack(Items.IRON_INGOT, 5));
        in.set(1, StackStorageCheck.box(new ItemStack(Items.IRON_INGOT, 6)));
        BackpackData.write(bag, in);
        WornBackpack.set(player, bag);
        stack();
        List<ItemStack> now = BackpackData.read(WornBackpack.get(player));
        check(inv.getItem(9).getCount() == 20 && now.get(0).getCount() == 5 && Shulkers.isShulker(now.get(1))
                && count(near, Items.IRON_INGOT) == 1, "item assigned out of range was stored elsewhere");
        StashConfig.get().range = range;
        WornBackpack.set(player, ItemStack.EMPTY);
        stand();

        // personal beats global, for that player
        wipe();
        other.clearContent();
        Container third = chest(base.offset(-3, 0, 0));
        check(edit(b, true, Op.ADD, "iron_ingot") == Status.OK, "global");
        check(edit(base.offset(-3, 0, 0), false, Op.ADD, "iron_ingot") == Status.OK, "personal");
        stack();
        check(count(third, Items.IRON_INGOT) == 20 && count(other, Items.IRON_INGOT) == 0, "personal assignment did not win");

        // restock still takes from any chest
        inv.clearContent();
        inv.setItem(9, new ItemStack(Items.IRON_INGOT, 1));
        StashModule.forgetCooldown(player.getUUID());
        StashModule.handle(player, StashService.RESTOCK, 0L, "");
        check(inv.getItem(9).getCount() > 1, "restock stopped working with assignments");

        // an assigned empty box moves only because it was asked for
        wipe();
        third.clearContent();
        inv.clearContent();
        inv.setItem(9, new ItemStack(Items.SHULKER_BOX));
        check(edit(b, true, Op.ADD, "shulker_box") == Status.OK, "assign box");
        stack();
        check(inv.getItem(9).isEmpty() && other.getItem(0).is(Items.SHULKER_BOX), "assigned empty box not stored");

        // switched off: back to normal
        wipe();
        other.clearContent();
        check(edit(b, true, Op.ADD, "iron_ingot") == Status.OK, "assign");
        StashConfig.get().assignments = false;
        inv.setItem(9, new ItemStack(Items.IRON_INGOT, 3));
        near.setItem(0, new ItemStack(Items.IRON_INGOT, 1));
        stack();
        check(inv.getItem(9).isEmpty() && count(other, Items.IRON_INGOT) == 0, "assignments applied while off");
        check(edit(b, true, Op.ADD, "dirt") == Status.DISABLED, "edit while off");
        StashConfig.get().assignments = true;
        remove(a);
        remove(b);
        remove(far);
        remove(base.offset(-3, 0, 0));
    }

    private void identity() {
        wipe();
        BlockPos left = base.offset(0, 0, -2), right = left.east();
        chest(left);
        chest(right);
        check(edit(left, true, Op.ADD, "dirt") == Status.OK, "assign single");
        // it becomes a double chest: still one entry, editable from either half
        BlockState half = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH);
        level.setBlock(left, half.setValue(ChestBlock.TYPE, ChestType.LEFT), 2);
        level.setBlock(right, half.setValue(ChestBlock.TYPE, ChestType.RIGHT), 2);
        check(edit(right, true, Op.ADD, "sand") == Status.OK, "assign other half");
        List<ChestAssignment> all = ChestAssignments.global(server);
        check(all.size() == 1 && all.get(0).items().size() == 2 && all.get(0).otherHalf() != null, "double chest is not one entry: " + all);
        BlockPos primary = all.get(0).pos(), second = all.get(0).otherHalf();
        // the primary half breaks: the rules follow the half that stays
        remove(primary);
        level.setBlock(second, Blocks.CHEST.defaultBlockState(), 2);
        all = ChestAssignments.global(server);
        check(all.size() == 1 && all.get(0).pos().equals(second) && all.get(0).otherHalf() == null
                && all.get(0).state() == ChestState.PRESENT, "rules did not follow the surviving half: " + all);
        // destroyed: marked, kept, and its items are not sent elsewhere
        remove(second);
        all = ChestAssignments.global(server);
        check(all.size() == 1 && all.get(0).state() == ChestState.MISSING, "missing chest not marked: " + all);
        Container near = chest(base);
        near.setItem(0, new ItemStack(Items.DIRT, 1));
        player.getInventory().clearContent();
        player.getInventory().setItem(9, new ItemStack(Items.DIRT, 4));
        stack();
        check(player.getInventory().getItem(9).getCount() == 4, "item of a destroyed chest went elsewhere");
        // rebuilt: unmarked
        chest(second);
        check(ChestAssignments.global(server).get(0).state() == ChestState.PRESENT, "rebuilt chest still missing");
        remove(second);
        Assignments.forget(player.getUUID());
        check(Assignments.remove(player, second, true) == Status.OK && ChestAssignments.global(server).isEmpty(), "could not remove a gone chest");
        remove(base);
    }

    private void permissions() {
        wipe();
        chest(base);
        check(edit(base.above(3), true, Op.ADD, "dirt") == Status.NOT_A_CONTAINER, "air accepted");
        check(edit(base.offset(30, 0, 0), true, Op.ADD, "dirt") == Status.TOO_FAR, "far edit accepted");
        level.setBlock(base.above(), Blocks.STONE.defaultBlockState(), 2);
        check(edit(base, true, Op.ADD, "dirt") == Status.NO_ACCESS, "blocked chest accepted");
        level.setBlock(base.above(), Blocks.AIR.defaultBlockState(), 2);
        check(edit(base, true, Op.ADD, "no_such_item") == Status.BAD_ITEM, "unknown item accepted");
        check(edit(base, true, Op.ADD, "air") == Status.BAD_ITEM, "air item accepted");
        check(edit(base, true, Op.ICON, "nope:nope") == Status.BAD_ITEM, "unknown icon accepted");
        check(edit(base, true, Op.NAME, "§cOres\n" + "x".repeat(100)) == Status.OK, "name");
        String name = ChestAssignments.global(server).get(0).name();
        check(name.length() == Assignments.MAX_NAME && name.startsWith("cOres"), "name not cleaned: " + name);
        Assignments.forget(player.getUUID());
        int accepted = 0;
        for (int i = 0; i < 100; i++) {
            if (Assignments.edit(player, base, false, Op.NAME, "n" + i) == Status.OK) accepted++;
        }
        check(accepted == 20, "rate limit let through " + accepted);
        var loot = (net.minecraft.world.level.block.entity.ChestBlockEntity) level.getBlockEntity(base);
        loot.setLootTable(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE,
                net.minecraft.resources.Identifier.withDefaultNamespace("chests/simple_dungeon")), 1L);
        check(edit(base, true, Op.ADD, "dirt") == Status.NO_ACCESS, "loot chest accepted");
        loot.setLootTable(null);
        remove(base);
    }

    private void command(String text) {
        Assignments.forget(player.getUUID());
        server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), text);
    }

    private void commands() {
        wipe();
        Container c = chest(base);
        c.setItem(0, new ItemStack(Items.COAL, 2));
        c.setItem(1, StackStorageCheck.box(new ItemStack(Items.COPPER_INGOT, 2)));
        c.setItem(2, new ItemStack(Items.SHULKER_BOX));
        stand();
        Vec3 eye = player.getEyePosition(), at = Vec3.atCenterOf(base);
        Vec3 d = at.subtract(eye);
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
        player.setYRot(yaw);
        player.setYHeadRot(yaw);
        player.setXRot(pitch);
        player.yRotO = yaw;
        player.xRotO = pitch;
        player.yHeadRotO = yaw;
        UUID me = player.getUUID();
        command("lumenstashrange assign personal contents");
        List<ChestAssignment> mine = ChestAssignments.personal(server, me);
        check(mine.size() == 1 && mine.get(0).items().equals(List.of("minecraft:coal", "minecraft:copper_ingot")),
                "assign contents: " + mine);
        command("lumenstashrange assign global minecraft:diamond");
        command("lumenstashrange icon global emerald");
        command("lumenstashrange name global Gems and more");
        ChestAssignment g = ChestAssignments.global(server).get(0);
        check(g.items().equals(List.of("minecraft:diamond")) && g.icon().equals("minecraft:emerald") && g.name().equals("Gems and more"),
                "global commands: " + g);
        command("lumenstashrange unassign personal coal");
        check(ChestAssignments.personal(server, me).get(0).items().equals(List.of("minecraft:copper_ingot")), "unassign");
        command("lumenstashrange unassign personal all");
        check(ChestAssignments.personal(server, me).isEmpty(), "unassign all");
        command("lumenstashrange list");
        var root = server.getCommands().getDispatcher().getRoot().getChild("lumenstashrange");
        var source = player.createCommandSourceStack();
        check(root.canUse(source) && root.getChild("assign").canUse(source) && !root.getChild("set").canUse(source),
                "permissions of /stashrange");
        var labels = AssignSync.labels(player);
        check(labels.size() == 1 && labels.get(0).name().equals("Gems and more"), "labels: " + labels);
        remove(base);
    }

    private void api() {
        wipe();
        chest(base);
        String dim = "minecraft:overworld";
        UUID someone = new UUID(1, 2);
        AssignmentResult r = ChestAssignments.set(server, dim, base, someone, List.of("dirt", "minecraft:dirt", "sand"), "sand", "Pit");
        check(r.ok() && r.assignment().items().size() == 2 && r.assignment().owner().equals(someone), "api set: " + r);
        check(ChestAssignments.owners(server).contains(someone), "owners");
        check(ChestAssignments.get(server, dim, base, someone).isPresent() && ChestAssignments.get(server, dim, base, null).isEmpty(), "api get");
        check(ChestAssignments.set(server, dim, base, null, List.of("nope"), "", "").status() == AssignmentResult.Status.BAD_ITEM, "api bad item");
        check(ChestAssignments.set(server, "minecraft:nowhere", base, null, List.of(), "", "a").status()
                == AssignmentResult.Status.UNKNOWN_DIMENSION, "api bad dimension");
        check(ChestAssignments.set(server, dim, base.above(5), null, List.of("dirt"), "", "").status()
                == AssignmentResult.Status.NOT_A_CONTAINER, "api on air");
        BlockPos unloaded = new BlockPos(900_000, 70, 900_000);
        check(ChestAssignments.set(server, dim, unloaded, null, List.of("dirt"), "", "").status() == AssignmentResult.Status.NOT_LOADED, "api unloaded");
        check(!Assignments.loaded(level, unloaded), "the API loaded a chunk");
        // an entry in an unloaded chunk is kept as it is
        var s = Assignments.store(server);
        var far = new dev.lumenmc.inventory.stash.assign.AssignmentStore.Chest();
        far.dim = dim;
        far.x = unloaded.getX();
        far.y = unloaded.getY();
        far.z = unloaded.getZ();
        far.global = new dev.lumenmc.inventory.stash.assign.AssignmentStore.Rule();
        far.global.items.add("minecraft:stick");
        s.chests().add(far);
        s.save();
        check(ChestAssignments.global(server).stream().anyMatch(a -> a.state() == ChestState.UNLOADED && a.pos().equals(unloaded)), "unloaded state");
        // persisted
        check(Assignments.reload(server) && ChestAssignments.global(server).size() == 1
                && ChestAssignments.personal(server, someone).size() == 1, "rules were not persisted");
        check(ChestAssignments.remove(server, dim, base, someone).ok() && ChestAssignments.personal(server, someone).isEmpty(), "api remove");
        check(ChestAssignments.remove(server, dim, base, someone).status() == AssignmentResult.Status.NOTHING, "api remove twice");
        check(ChestAssignments.remove(server, dim, unloaded, null).ok(), "api remove unloaded");
        try {
            CompletableFuture.supplyAsync(() -> ChestAssignments.global(server)).join();
            check(false, "the API ran off the server thread");
        } catch (java.util.concurrent.CompletionException expected) {
            check(expected.getCause() instanceof IllegalStateException, "off thread: " + expected.getCause());
        }
        remove(base);
    }

    private void brokenFile() {
        wipe();
        Container c = chest(base);
        c.setItem(0, new ItemStack(Items.DIRT, 1));
        Path file = server.getWorldPath(LevelResource.ROOT).resolve("lumeninventory/assignments.json");
        try {
            Files.writeString(file, "{ \"chests\": [");
            check(!Assignments.reload(server), "broken file loaded");
            check(edit(base, true, Op.ADD, "dirt") == Status.BROKEN, "edit on a broken file");
            check(!ChestAssignments.available(server), "available on a broken file");
            player.getInventory().clearContent();
            player.getInventory().setItem(9, new ItemStack(Items.DIRT, 4));
            stack();
            check(player.getInventory().getItem(9).getCount() == 4, "quick stack ran with a broken assignments file");
            check(Files.readString(file).equals("{ \"chests\": ["), "broken file was written over");
            Files.delete(file);
            check(Assignments.reload(server), "reload after fixing");
        } catch (IOException e) {
            check(false, e.toString());
        }
        remove(base);
    }

    private static final Item[] TYPES = {Items.COBBLESTONE, Items.DIRT, Items.SAND, Items.IRON_INGOT, Items.BREAD, Items.ENDER_PEARL};

    private ItemStack some(Random rnd) {
        Item it = TYPES[rnd.nextInt(TYPES.length)];
        ItemStack s = new ItemStack(it);
        s.setCount(1 + rnd.nextInt(s.getMaxStackSize()));
        return s;
    }

    private ItemStack anything(Random rnd) {
        int r = rnd.nextInt(12);
        if (r < 4) return ItemStack.EMPTY;
        if (r == 4) return new ItemStack(Items.SHULKER_BOX);
        if (r == 5) return StackStorageCheck.box(some(rnd));
        if (r == 6) return StackStorageCheck.box(some(rnd), some(rnd), some(rnd));
        return some(rnd);
    }

    /** Random rules over random contents: nothing lost, and an assigned item never grows anywhere else. */
    private void fuzz() {
        wipe();
        List<BlockPos> spots = List.of(base, base.offset(3, 0, 0), base.offset(-3, 0, 0), base.offset(0, 0, -3), base.offset(0, 0, 40));
        List<Container> all = new ArrayList<>();
        for (BlockPos p : spots) all.add(chest(p));
        Random rnd = new Random(8122026);
        String me = player.getUUID().toString();
        var inv = player.getInventory();
        int range = StashConfig.get().range;
        StashConfig.get().range = 16;
        int runs = 400, changed = 0;
        for (int run = 0; run < runs && ok; run++) {
            var s = Assignments.store(server);
            s.chests().clear();
            // scope -> item -> chests allowed
            Map<String, List<Integer>> global = new HashMap<>(), personal = new HashMap<>();
            for (int i = 0; i < spots.size(); i++) {
                var e = new dev.lumenmc.inventory.stash.assign.AssignmentStore.Chest();
                e.dim = "minecraft:overworld";
                e.x = spots.get(i).getX();
                e.y = spots.get(i).getY();
                e.z = spots.get(i).getZ();
                for (String owner : new String[]{null, me}) {
                    if (rnd.nextInt(3) != 0) continue;
                    var rule = new dev.lumenmc.inventory.stash.assign.AssignmentStore.Rule();
                    for (Item item : TYPES) {
                        if (rnd.nextInt(4) != 0) continue;
                        String id = BuiltInRegistries.ITEM.getKey(item).toString();
                        rule.items.add(id);
                        (owner == null ? global : personal).computeIfAbsent(id, k -> new ArrayList<>()).add(i);
                    }
                    e.setRule(owner, rule);
                }
                if (e.hasRules()) s.chests().add(e);
            }
            for (Container c : all) {
                c.clearContent();
                for (int i = 0; i < c.getContainerSize(); i++) if (rnd.nextInt(3) == 0) c.setItem(i, anything(rnd));
            }
            inv.clearContent();
            for (int i = 0; i < 36; i++) inv.setItem(i, anything(rnd));
            ItemStack bag = ModItems.backpack();
            List<ItemStack> in = BackpackData.read(bag);
            for (int i = 0; i < 54; i++) in.set(i, anything(rnd));
            BackpackData.write(bag, in);
            WornBackpack.set(player, bag);
            StashPrefs.setClient(player.getUUID(), new StashPrefs.Choice(true, rnd.nextBoolean()));

            Map<String, Long> before = totals(all);
            int[][] was = new int[all.size()][TYPES.length];
            for (int i = 0; i < all.size(); i++) for (int t = 0; t < TYPES.length; t++) was[i][t] = count(all.get(i), TYPES[t]);
            stack();
            check(totals(all).equals(before), "run " + run + ": items not conserved");
            for (int i = 0; i < all.size(); i++) {
                for (int t = 0; t < TYPES.length; t++) {
                    String id = BuiltInRegistries.ITEM.getKey(TYPES[t]).toString();
                    List<Integer> allowed = personal.containsKey(id) ? personal.get(id) : global.get(id);
                    int now = count(all.get(i), TYPES[t]);
                    if (now > was[i][t]) changed++;
                    if (allowed != null && !allowed.contains(i)) {
                        check(now <= was[i][t], "run " + run + ": " + id + " went to a chest it is not assigned to");
                    }
                    if (i == 4) check(now == was[i][t], "run " + run + ": the out of range chest changed");
                }
            }
        }
        StashConfig.get().range = range;
        StashPrefs.setClient(player.getUUID(), null);
        check(changed > runs, "fuzz barely exercised: " + changed);
        log("fuzz " + runs + " runs, " + changed + " chest totals grew");
        for (BlockPos p : spots) remove(p);
    }

    private Map<String, Long> totals(List<Container> all) {
        Map<String, Long> m = new TreeMap<>();
        for (Container c : all) for (int i = 0; i < c.getContainerSize(); i++) StackStorageCheck.deep(m, c.getItem(i));
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) StackStorageCheck.deep(m, player.getInventory().getItem(i));
        StackStorageCheck.deep(m, WornBackpack.get(player));
        return m;
    }

    private void check(boolean condition, String message) {
        if (!condition) {
            ok = false;
            log("CHECK FAILED: " + message);
        }
    }

    private static void log(String s) {
        System.out.println("[AssignCheck] " + s);
    }
}
