package dev.lumenmc.inventory.chest.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

/** Builds a field of chests with random stacks and counts items so tests can prove nothing was lost. */
final class StressSupport {
    static final Item[] TYPES = {Items.STONE, Items.DIRT, Items.GRASS_BLOCK, Items.COBBLESTONE, Items.OAK_LOG,
            Items.SAND, Items.GRAVEL, Items.COAL, Items.IRON_INGOT, Items.DIAMOND, Items.BREAD, Items.OAK_PLANKS};

    private StressSupport() {}

    /** Loads the chunk and returns the first free block above the surface at x/z. */
    static BlockPos groundCenter(ServerLevel level, int x, int z) {
        level.setChunkForced(x >> 4, z >> 4, true);
        level.getChunk(x >> 4, z >> 4);
        int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, x, z);
        return new BlockPos(x, y, z);
    }

    /** Chests on an odd-coordinate grid (step 2) in {@code layers} layers; the centre column stays free. */
    static List<Container> buildChests(ServerLevel level, BlockPos center, int half, int layers, long seed) {
        int r = half + 2;
        for (int cx = (center.getX() - r) >> 4; cx <= (center.getX() + r) >> 4; cx++) {
            for (int cz = (center.getZ() - r) >> 4; cz <= (center.getZ() + r) >> 4; cz++) {
                level.setChunkForced(cx, cz, true);
                level.getChunk(cx, cz);
            }
        }
        Random rnd = new Random(seed);
        List<Container> out = new ArrayList<>();
        for (int dx = -half + 1; dx < half; dx += 2) {
            for (int dz = -half + 1; dz < half; dz += 2) {
                for (int l = 0; l < layers; l++) {
                    BlockPos pos = center.offset(dx, 1 + l * 2, dz);
                    level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), 2);
                    level.setBlock(pos, Blocks.CHEST.defaultBlockState(), 2);
                    BlockEntity be = level.getBlockEntity(pos);
                    if (!(be instanceof Container c)) throw new IllegalStateException("no chest at " + pos);
                    int stacks = 1 + rnd.nextInt(3);
                    for (int i = 0; i < stacks; i++) {
                        c.setItem(rnd.nextInt(c.getContainerSize()),
                                new ItemStack(TYPES[rnd.nextInt(TYPES.length)], 1 + rnd.nextInt(64)));
                    }
                    out.add(c);
                }
            }
        }
        return out;
    }

    static void giveShulkers(ServerPlayer player, int n) {
        player.getInventory().clearContent();
        // the job only uses shulkers in the main inventory (slots 9..35), never the hotbar
        for (int i = 0; i < n && i < 27; i++) player.getInventory().setItem(9 + i, new ItemStack(Items.SHULKER_BOX));
    }

    static Map<String, Long> count(List<Container> chests, ServerPlayer player) {
        Map<String, Long> m = new TreeMap<>();
        for (Container c : chests) {
            for (int i = 0; i < c.getContainerSize(); i++) add(m, c.getItem(i));
        }
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack s = player.getInventory().getItem(i);
            ItemContainerContents contents = s.get(DataComponents.CONTAINER);
            if (contents != null) {
                contents.nonEmptyItemCopyStream().forEach(inner -> add(m, inner));
            } else {
                add(m, s);
            }
        }
        for (ItemStack s : BackpackStress.contents(player)) addDeep(m, s);
        return m;
    }

    private static void add(Map<String, Long> m, ItemStack s) {
        if (s.isEmpty()) return;
        m.merge(BuiltInRegistries.ITEM.getKey(s.getItem()).toString(), (long) s.getCount(), Long::sum);
    }

    /** Number of distinct item types inside each non-empty shulker; max over shulkers. */
    static int maxTypesPerShulker(ServerPlayer player) {
        int max = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemContainerContents c = player.getInventory().getItem(i).get(DataComponents.CONTAINER);
            if (c == null) continue;
            max = Math.max(max, (int) c.nonEmptyItemCopyStream().map(s -> s.getItem()).distinct().count());
        }
        return max;
    }

    static long chestItems(List<Container> chests) {
        long n = 0;
        for (Container c : chests) {
            for (int i = 0; i < c.getContainerSize(); i++) n += c.getItem(i).getCount();
        }
        return n;
    }

    /** Counts every item that still exists: live chests, the player (incl. shulker contents), held-out stacks and dropped items. */
    static Map<String, Long> countLive(ServerLevel level, List<BlockPos> chestPositions, ServerPlayer player,
                                       List<ItemStack> external) {
        Map<String, Long> m = new TreeMap<>();
        for (BlockPos pos : chestPositions) {
            if (level.getBlockEntity(pos) instanceof Container c) {
                for (int i = 0; i < c.getContainerSize(); i++) add(m, c.getItem(i));
            }
        }
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) addDeep(m, player.getInventory().getItem(i));
        for (ItemStack s : external) addDeep(m, s);
        for (ItemStack s : BackpackStress.contents(player)) addDeep(m, s);
        BlockPos c0 = player.blockPosition();
        net.minecraft.world.phys.AABB box = new net.minecraft.world.phys.AABB(c0).inflate(30);
        for (net.minecraft.world.entity.item.ItemEntity e
                : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, box)) {
            ItemStack s = e.getItem();
            if (s.is(Items.CHEST)) continue; // the broken chest blocks themselves
            add(m, s);
        }
        return m;
    }

    private static void addDeep(Map<String, Long> m, ItemStack s) {
        ItemContainerContents contents = s.get(DataComponents.CONTAINER);
        if (contents != null) contents.nonEmptyItemCopyStream().forEach(inner -> add(m, inner));
        else add(m, s);
    }

    /** Exact key: item plus every component except the shulker's contents (those are counted one by one). */
    static String exactKey(ItemStack s) {
        ItemStack c = s.copyWithCount(1);
        c.remove(DataComponents.CONTAINER);
        return BuiltInRegistries.ITEM.getKey(c.getItem()) + "#" + ItemStack.hashItemAndComponents(c);
    }

    private static void addExact(Map<String, Long> m, ItemStack s) {
        if (s.isEmpty()) return;
        m.merge(exactKey(s), (long) s.getCount(), Long::sum);
        ItemContainerContents contents = s.get(DataComponents.CONTAINER);
        if (contents != null) contents.nonEmptyItemCopyStream().forEach(inner -> addExact(m, inner));
    }

    /**
     * Counts every item by item AND components, shulker contents included: live chests, the whole player inventory,
     * the ender chest, the worn backpack, and item entities within 40 blocks of {@code around} (chest blocks excepted).
     */
    static Map<String, Long> countExact(ServerLevel level, List<BlockPos> chestPositions, ServerPlayer player, BlockPos around) {
        Map<String, Long> m = new TreeMap<>();
        for (BlockPos pos : chestPositions) {
            if (level.getBlockEntity(pos) instanceof Container c) {
                for (int i = 0; i < c.getContainerSize(); i++) addExact(m, c.getItem(i));
            }
        }
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) addExact(m, player.getInventory().getItem(i));
        for (int i = 0; i < player.getEnderChestInventory().getContainerSize(); i++) addExact(m, player.getEnderChestInventory().getItem(i));
        for (ItemStack s : BackpackStress.contents(player)) addExact(m, s);
        net.minecraft.world.phys.AABB box = new net.minecraft.world.phys.AABB(around).inflate(40);
        for (net.minecraft.world.entity.item.ItemEntity e
                : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, box)) {
            if (e.getItem().is(Items.CHEST)) continue;
            addExact(m, e.getItem());
        }
        return m;
    }

    static List<BlockPos> positions(List<Container> chests) {
        List<BlockPos> out = new ArrayList<>();
        for (Container c : chests) out.add(((BlockEntity) c).getBlockPos());
        return out;
    }
}
