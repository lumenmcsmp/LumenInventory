package dev.lumenmc.inventory.craft.gametest;

import dev.lumenmc.inventory.oneclick.stonecutter.StonecutterPort;
import dev.lumenmc.inventory.oneclick.stonecutter.StonecutterSequence;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/**
 * The stonecutter quick craft at menu level: the same click sequence the client sends, run against a real StonecutterMenu
 * with every mixin of the mod loaded. Stone gives one stone brick per stone, so stone + bricks is constant.
 */
final class StonecutterCheck {
    private StonecutterCheck() {}

    private static final class Port implements StonecutterPort {
        final ServerPlayer player;
        final StonecutterMenu menu;

        Port(ServerPlayer player, StonecutterMenu menu) {
            this.player = player;
            this.menu = menu;
        }

        @Override public ItemStack slot(int i) { return menu.getSlot(i).getItem(); }
        @Override public void click(int slot, int button, ContainerInput input) { menu.clicked(slot, button, input, player); }
        @Override public void select(int recipe) { menu.clickMenuButton(player, recipe); }
        @Override public int find(Predicate<ItemStack> ingredient) {
            for (var s : menu.slots) if (s.container == player.getInventory() && ingredient.test(s.getItem())) return s.index;
            return -1;
        }
    }

    static void run(ServerPlayer player, BlockPos pos, BiConsumer<Boolean, String> ck) {
        var level = player.level();
        level.setBlock(pos, Blocks.STONECUTTER.defaultBlockState(), 2);
        Inventory inv = player.getInventory();
        StonecutterMenu menu = new StonecutterMenu(77, inv, ContainerLevelAccess.create(level, pos));
        player.containerMenu = menu;
        Port port = new Port(player, menu);
        Predicate<ItemStack> stone = s -> s.is(Items.STONE);

        inv.clearContent();
        menu.container.setItem(0, new ItemStack(Items.STONE, 10));
        int bricks = recipeFor(menu, player, Items.STONE_BRICKS);
        ck.accept(bricks >= 0, "no stone bricks recipe");
        menu.clickMenuButton(player, bricks);
        ck.accept(!menu.clickMenuButton(player, bricks), "vanilla answers false for the already selected recipe (why the screen mixin exists)");

        // plain click: exactly one brick, however much is in the input
        drive(port, new StonecutterSequence(port, bricks, stone, false, false), ck);
        ck.accept(count(inv, Items.STONE_BRICKS) == 1, "click cut one, got " + count(inv, Items.STONE_BRICKS));
        ck.accept(total(player, menu) == 10, "click: not conserved " + total(player, menu));
        ck.accept(menu.getSlot(0).getItem().getCount() == 1, "click left one in the input: " + menu.getSlot(0).getItem());

        // click again on the same recipe: one more
        menu.clickMenuButton(player, bricks);
        drive(port, new StonecutterSequence(port, bricks, stone, false, false), ck);
        ck.accept(count(inv, Items.STONE_BRICKS) == 2 && total(player, menu) == 10, "second click: " + count(inv, Items.STONE_BRICKS));

        // shift click on the recipe: the whole stack, gathered from the inventory
        menu.clickMenuButton(player, bricks);
        drive(port, new StonecutterSequence(port, bricks, stone, false, true), ck);
        ck.accept(count(inv, Items.STONE_BRICKS) == 10, "shift click cut everything, got " + count(inv, Items.STONE_BRICKS));
        ck.accept(total(player, menu) == 10, "shift click: not conserved");

        // plain shift click on the output slot (vanilla, with this mod's shift click hooks in place)
        inv.clearContent();
        menu.container.setItem(0, new ItemStack(Items.STONE, 20));
        menu.clickMenuButton(player, bricks);
        menu.clicked(1, 0, ContainerInput.QUICK_MOVE, player);
        ck.accept(count(inv, Items.STONE_BRICKS) == 20 && menu.getSlot(0).getItem().isEmpty(), "shift click on the output: " + count(inv, Items.STONE_BRICKS));

        // full inventory: a plain click cannot isolate one stone, so it cuts nothing and loses nothing
        inv.clearContent();
        for (int i = 0; i < 36; i++) inv.setItem(i, new ItemStack(Items.DIRT, 64));
        menu.container.setItem(0, new ItemStack(Items.STONE, 12));
        menu.clickMenuButton(player, bricks);
        drive(port, new StonecutterSequence(port, bricks, stone, false, false), ck);
        ck.accept(menu.getSlot(0).getItem().getCount() == 12 && count(inv, Items.STONE_BRICKS) == 0, "full inventory: nothing cut");

        // drop one / drop a stack
        inv.clearContent();
        level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(16)).forEach(ItemEntity::discard);
        menu.container.setItem(0, new ItemStack(Items.STONE, 5));
        menu.clickMenuButton(player, bricks);
        drive(port, new StonecutterSequence(port, bricks, stone, true, false), ck);
        ck.accept(dropped(player, pos) == 1 && total(player, menu) == 4, "drop one: " + dropped(player, pos) + "/" + total(player, menu));
        menu.clickMenuButton(player, bricks);
        drive(port, new StonecutterSequence(port, bricks, stone, true, true), ck);
        ck.accept(dropped(player, pos) == 5 && total(player, menu) == 0, "drop stack: " + dropped(player, pos) + "/" + total(player, menu));

        level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(16)).forEach(ItemEntity::discard);
        menu.removed(player);
        player.containerMenu = player.inventoryMenu;
        inv.clearContent();
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        System.out.println("[LumenInventory test] stonecutter sequences ok");
    }

    private static void drive(Port port, StonecutterSequence seq, BiConsumer<Boolean, String> ck) {
        for (int step = 0; step < 4; step++) {
            if (port.slot(1).isEmpty()) {
                ck.accept(false, "no result to take at step " + step);
                return;
            }
            if (seq.onResult()) return;
        }
        ck.accept(false, "sequence never finished");
    }

    private static int recipeFor(StonecutterMenu menu, ServerPlayer player, Item wanted) {
        for (int i = 0; i < menu.getNumberOfVisibleRecipes(); i++) {
            var recipe = menu.getVisibleRecipes().entries().get(i).recipe().recipe().orElse(null);
            if (recipe != null && recipe.value().assemble(new net.minecraft.world.item.crafting.SingleRecipeInput(menu.getSlot(0).getItem())).is(wanted)) return i;
        }
        return -1;
    }

    private static int count(Inventory inv, Item item) {
        int n = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(item)) n += inv.getItem(i).getCount();
        return n;
    }

    private static int dropped(ServerPlayer player, BlockPos pos) {
        return player.level().getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(16)).stream()
                .filter(e -> e.getItem().is(Items.STONE_BRICKS)).mapToInt(e -> e.getItem().getCount()).sum();
    }

    /** Stone and bricks in the inventory, the cursor and the input slot. */
    private static int total(ServerPlayer player, StonecutterMenu menu) {
        Inventory inv = player.getInventory();
        ItemStack in = menu.getSlot(0).getItem(), cursor = menu.getCarried();
        return count(inv, Items.STONE) + count(inv, Items.STONE_BRICKS) + (in.is(Items.STONE) ? in.getCount() : 0)
                + (cursor.isEmpty() ? 0 : cursor.getCount());
    }
}
