package dev.lumenmc.inventory.craft.gametest;

import dev.lumenmc.backpacks.BackpackData;
import dev.lumenmc.backpacks.ModItems;
import dev.lumenmc.backpacks.WornBackpack;
import dev.lumenmc.inventory.core.Shulkers;
import dev.lumenmc.inventory.craft.CraftModule;
import dev.lumenmc.inventory.craft.CraftSettings;
import dev.lumenmc.inventory.tidyup.server.LockMasks;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.RecipeBookMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** Recipe book placement from shulkers, backpacks and containers, through the real {@code handlePlacement}. */
final class ShulkerCraftCheck {
    private final ServerPlayer player;
    private final Inventory inv;
    private final BlockPos table;
    private final BiConsumer<Boolean, String> ck;
    private CraftingMenu menu;

    private ShulkerCraftCheck(ServerPlayer player, BlockPos table, BiConsumer<Boolean, String> ck) {
        this.player = player;
        this.inv = player.getInventory();
        this.table = table;
        this.ck = ck;
    }

    static void run(ServerPlayer player, BlockPos table, BiConsumer<Boolean, String> ck) {
        new ShulkerCraftCheck(player, table, ck).all();
    }

    private CraftSettings start() {
        if (menu != null) {
            for (var slot : menu.getInputGridSlots()) slot.set(ItemStack.EMPTY);
        }
        for (var slot : player.inventoryMenu.getInputGridSlots()) slot.set(ItemStack.EMPTY);
        player.containerMenu = player.inventoryMenu;
        player.inventoryMenu.setCarried(ItemStack.EMPTY);
        inv.clearContent();
        WornBackpack.set(player, ItemStack.EMPTY);
        LockMasks.remove(player.getUUID());
        drops().forEach(ItemEntity::discard);
        CraftSettings s = new CraftSettings();
        CraftModule.setClient(player.getUUID(), s);
        return s;
    }

    private CraftingMenu openTable() {
        menu = new CraftingMenu(88, inv, ContainerLevelAccess.create(player.level(), table));
        player.containerMenu = menu;
        return menu;
    }

    @SuppressWarnings("unchecked")
    private RecipeBookMenu.PostPlaceAction place(AbstractCraftingMenu m, String recipe, boolean max) {
        RecipeHolder<?> holder = player.level().getServer().getRecipeManager()
                .byKey(ResourceKey.create(Registries.RECIPE, Identifier.withDefaultNamespace(recipe))).orElseThrow();
        return m.handlePlacement(max, false, holder, player.level(), inv);
    }

    private static ItemStack box(ItemStack... contents) {
        ItemStack box = new ItemStack(Items.SHULKER_BOX);
        NonNullList<ItemStack> items = Shulkers.read(box);
        for (int i = 0; i < contents.length; i++) items.set(i, contents[i]);
        Shulkers.write(box, items);
        return box;
    }

    private static int inBox(ItemStack box, Item item) {
        return Shulkers.read(box).stream().filter(s -> s.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    private static int grid(AbstractCraftingMenu m, Item item) {
        return m.getInputGridSlots().stream().map(s -> s.getItem()).filter(s -> s.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    private List<ItemEntity> drops() {
        return player.level().getEntitiesOfClass(ItemEntity.class, new AABB(table).inflate(16));
    }

    private int dropped(Item item) {
        return drops().stream().filter(e -> e.getItem().is(item)).mapToInt(e -> e.getItem().getCount()).sum();
    }

    private void all() {
        player.level().setBlock(table, Blocks.CRAFTING_TABLE.defaultBlockState(), 2);
        fromInventoryShulker();
        fullInventory();
        backpackAndInventoryGrid();
        locksAndExclusions();
        ownItemsAreNeverSpent();
        containers();
        gridReturnsToLockedSlot();
        off();
        start();
        player.level().setBlock(table, Blocks.AIR.defaultBlockState(), 2);
        System.out.println("[LumenInventory test] shulker crafting ok");
    }

    private void fromInventoryShulker() {
        start();
        inv.setItem(10, box(new ItemStack(Items.OAK_PLANKS, 40)));
        CraftingMenu m = openTable();
        place(m, "stick", false);
        ck.accept(grid(m, Items.OAK_PLANKS) == 2 && inBox(inv.getItem(10), Items.OAK_PLANKS) == 38, "one stick craft from the shulker: " + grid(m, Items.OAK_PLANKS));
        ck.accept(m.getResultSlot().getItem().is(Items.STICK), "result computed: " + m.getResultSlot().getItem());
        place(m, "stick", false);
        ck.accept(grid(m, Items.OAK_PLANKS) == 4 && inBox(inv.getItem(10), Items.OAK_PLANKS) == 36, "a second click adds one more");
        m.clicked(0, 0, ContainerInput.QUICK_MOVE, player);
        ck.accept(inv.countItem(Items.STICK) == 8 && inv.countItem(Items.OAK_PLANKS) + grid(m, Items.OAK_PLANKS) + inBox(inv.getItem(findBox()), Items.OAK_PLANKS) == 36,
                "taking the result consumes only what is in the grid: sticks " + inv.countItem(Items.STICK));

        // shift click: a full stack per slot, inventory first
        start();
        inv.setItem(10, box(new ItemStack(Items.OAK_PLANKS, 64), new ItemStack(Items.OAK_PLANKS, 64), new ItemStack(Items.OAK_PLANKS, 10)));
        inv.setItem(11, new ItemStack(Items.OAK_PLANKS, 5));
        m = openTable();
        place(m, "stick", true);
        ck.accept(grid(m, Items.OAK_PLANKS) == 128 && inv.getItem(11).isEmpty(), "shift fills stacks, loose planks first: " + grid(m, Items.OAK_PLANKS));
        ck.accept(inBox(inv.getItem(10), Items.OAK_PLANKS) == 138 + 5 - 128, "conserved: " + inBox(inv.getItem(10), Items.OAK_PLANKS));

        // something else in the grid goes back first
        place(m, "crafting_table", false);
        ck.accept(grid(m, Items.OAK_PLANKS) == 4, "switching recipe: " + grid(m, Items.OAK_PLANKS));
        ck.accept(grid(m, Items.OAK_PLANKS) + inv.countItem(Items.OAK_PLANKS) + inBox(inv.getItem(findBox()), Items.OAK_PLANKS) == 143, "switching conserved");
    }

    private int findBox() {
        for (int i = 0; i < 36; i++) if (Shulkers.isShulkerItem(inv.getItem(i))) return i;
        return 0;
    }

    private void fullInventory() {
        start();
        for (int i = 0; i < 36; i++) inv.setItem(i, new ItemStack(Items.DIRT, 64));
        inv.setItem(10, box(new ItemStack(Items.OAK_PLANKS, 16)));
        CraftingMenu m = openTable();
        place(m, "crafting_table", false);
        ck.accept(grid(m, Items.OAK_PLANKS) == 4 && inBox(inv.getItem(10), Items.OAK_PLANKS) == 12, "full inventory still places from the shulker");
        m.removed(player);
        int total = inv.countItem(Items.OAK_PLANKS) + inBox(inv.getItem(10), Items.OAK_PLANKS) + grid(m, Items.OAK_PLANKS) + dropped(Items.OAK_PLANKS);
        ck.accept(total == 16 && grid(m, Items.OAK_PLANKS) == 0, "closing with a full inventory loses nothing: " + total);
        player.containerMenu = player.inventoryMenu;
        menu = null;
    }

    private void backpackAndInventoryGrid() {
        start();
        ItemStack bag = ModItems.backpack();
        List<ItemStack> in = BackpackData.read(bag);
        in.set(0, new ItemStack(Items.OAK_PLANKS, 1));
        in.set(1, box(new ItemStack(Items.OAK_PLANKS, 9)));
        BackpackData.write(bag, in);
        WornBackpack.set(player, bag);
        var m = player.inventoryMenu;
        place(m, "crafting_table", false);
        List<ItemStack> after = BackpackData.read(WornBackpack.get(player));
        ck.accept(grid(m, Items.OAK_PLANKS) == 4, "2x2 grid from backpack and its shulker: " + grid(m, Items.OAK_PLANKS));
        ck.accept(after.get(0).isEmpty() && inBox(after.get(1), Items.OAK_PLANKS) == 6, "backpack updated: " + after.get(0) + " / " + inBox(after.get(1), Items.OAK_PLANKS));
        ck.accept(m.getResultSlot().getItem().is(Items.CRAFTING_TABLE), "2x2 result: " + m.getResultSlot().getItem());
        ck.accept(CraftModule.extras(player, m).getOrDefault(Items.OAK_PLANKS, 0) == 6, "extras for the recipe book: " + CraftModule.extras(player, m));
    }

    /** The only ingredients are in the grid and, handed back, land in a locked slot: a ghost recipe, never an exception. */
    private void gridReturnsToLockedSlot() {
        start();
        for (int i = 0; i < 36; i++) if (i != 9) inv.setItem(i, new ItemStack(Items.DIRT, 64));
        LockMasks.set(player.getUUID(), 1L << 9);
        CraftingMenu m = openTable();
        m.getInputGridSlots().get(0).set(new ItemStack(Items.OAK_PLANKS, 8));
        RecipeBookMenu.PostPlaceAction action = place(m, "chest", true);
        int total = inv.countItem(Items.OAK_PLANKS) + grid(m, Items.OAK_PLANKS) + dropped(Items.OAK_PLANKS);
        ck.accept(action == RecipeBookMenu.PostPlaceAction.PLACE_GHOST_RECIPE && total == 8, "grid into a locked slot: " + action + ", planks " + total);
    }

    private void locksAndExclusions() {
        start();
        inv.setItem(10, box(new ItemStack(Items.OAK_PLANKS, 16)));
        inv.setItem(11, new ItemStack(Items.OAK_PLANKS, 16));
        LockMasks.set(player.getUUID(), 1L << 10 | 1L << 11);
        CraftingMenu m = openTable();
        ck.accept(place(m, "stick", false) == RecipeBookMenu.PostPlaceAction.PLACE_GHOST_RECIPE, "only locked planks: ghost recipe");
        ck.accept(grid(m, Items.OAK_PLANKS) == 0 && inv.getItem(11).getCount() == 16 && inBox(inv.getItem(10), Items.OAK_PLANKS) == 16, "locked slots untouched");

        CraftSettings s = start();
        s.excludedItems = new ArrayList<>(List.of("#minecraft:planks"));
        inv.setItem(10, box(new ItemStack(Items.OAK_PLANKS, 16)));
        m = openTable();
        place(m, "stick", false);
        ck.accept(grid(m, Items.OAK_PLANKS) == 0 && inBox(inv.getItem(10), Items.OAK_PLANKS) == 16, "excluded items stay in the shulker");
    }

    private static ItemStack mirror() {
        ItemStack mirror = new ItemStack(Items.COMPASS);
        CompoundTag tag = new CompoundTag();
        tag.putString("lumenmirror", "mirror");
        mirror.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return mirror;
    }

    private void ownItemsAreNeverSpent() {
        // the mirror in the inventory is not used as the compass of a map, even though vanilla would
        start();
        inv.setItem(0, mirror());
        inv.setItem(1, new ItemStack(Items.PAPER, 8));
        CraftingMenu m = openTable();
        place(m, "map", false);
        ck.accept(inv.getItem(0).has(DataComponents.CUSTOM_DATA) && grid(m, Items.COMPASS) == 0, "mirror not spent from the inventory");
        inv.setItem(20, box(new ItemStack(Items.COMPASS)));
        place(m, "map", false);
        ck.accept(grid(m, Items.COMPASS) == 1 && inv.getItem(0).has(DataComponents.CUSTOM_DATA) && inBox(inv.getItem(20), Items.COMPASS) == 0,
                "the plain compass of the shulker is used instead");

        // a mirror inside a shulker is not used either, and a backpack is never the chest of a hopper
        start();
        inv.setItem(10, box(mirror(), new ItemStack(Items.PAPER, 8)));
        m = openTable();
        place(m, "map", false);
        ck.accept(inBox(inv.getItem(10), Items.COMPASS) == 1 && inBox(inv.getItem(10), Items.PAPER) == 8, "mirror in a shulker stays");
        start();
        inv.setItem(0, ModItems.backpack());
        inv.setItem(10, box(new ItemStack(Items.IRON_INGOT, 5)));
        m = openTable();
        place(m, "hopper", false);
        ck.accept(!inv.getItem(0).isEmpty() && inBox(inv.getItem(10), Items.IRON_INGOT) == 5, "the backpack was not used as a chest: " + inv.getItem(0));
    }

    private void containers() {
        CraftSettings s = start();
        BlockPos chest = table.offset(3, 0, 0), loot = table.offset(3, 0, 2);
        var level = player.level();
        level.setBlock(chest, Blocks.CHEST.defaultBlockState(), 2);
        level.setBlock(chest.above(), Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(loot, Blocks.CHEST.defaultBlockState(), 2);
        level.setBlock(loot.above(), Blocks.AIR.defaultBlockState(), 2);
        var lootBe = (net.minecraft.world.level.block.entity.ChestBlockEntity) level.getBlockEntity(loot);
        lootBe.setLootTable(ResourceKey.create(Registries.LOOT_TABLE, Identifier.withDefaultNamespace("chests/simple_dungeon")), 1L);
        Container c = (Container) level.getBlockEntity(chest);
        c.setItem(0, new ItemStack(Items.OAK_PLANKS, 12));

        CraftingMenu m = openTable();
        place(m, "stick", false);
        ck.accept(c.getItem(0).getCount() == 12, "containers are off unless the player asks");
        s.containers = true;
        place(m, "stick", false);
        ck.accept(grid(m, Items.OAK_PLANKS) == 2 && c.getItem(0).getCount() == 10, "from the nearby chest: " + c.getItem(0));
        ck.accept(lootBe.getLootTable() != null, "an unopened loot chest was generated");
        CraftModule.SERVER.get().containers = false;
        place(m, "stick", false);
        ck.accept(c.getItem(0).getCount() == 10, "the server can forbid containers");
        CraftModule.SERVER.get().containers = true;

        // the 2x2 grid never reaches into containers
        start().containers = true;
        place(player.inventoryMenu, "stick", false);
        ck.accept(c.getItem(0).getCount() == 10, "2x2 grid took from a chest");
        level.setBlock(chest, Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(loot, Blocks.AIR.defaultBlockState(), 2);
        drops().forEach(ItemEntity::discard);
    }

    private void off() {
        CraftSettings s = start();
        s.enabled = false;
        inv.setItem(10, box(new ItemStack(Items.OAK_PLANKS, 16)));
        CraftingMenu m = openTable();
        place(m, "stick", false);
        ck.accept(grid(m, Items.OAK_PLANKS) == 0 && inBox(inv.getItem(10), Items.OAK_PLANKS) == 16, "switched off: shulkers untouched");
        inv.setItem(0, new ItemStack(Items.OAK_PLANKS, 2));
        place(m, "stick", false);
        ck.accept(grid(m, Items.OAK_PLANKS) == 2, "vanilla placement still works");

        // a player without the mod: the command
        start();
        CraftModule.setClient(player.getUUID(), null);
        var server = player.level().getServer();
        server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), "lumen craft containers true");
        ck.accept(CraftModule.effective(player).containers && CraftModule.effective(player).enabled, "/lumen craft containers");
        server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), "lumen craft off");
        ck.accept(!CraftModule.effective(player).enabled, "/lumen craft off");
        server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), "lumen craft on");
    }
}
