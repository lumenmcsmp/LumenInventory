package dev.lumenmc.inventory.craft;

import dev.lumenmc.inventory.core.SpecialItems;
import dev.lumenmc.inventory.core.backpack.BackpackBridge;
import dev.lumenmc.inventory.core.source.ItemSource;
import dev.lumenmc.inventory.core.source.ItemSources;
import dev.lumenmc.inventory.restock.AutoRestock;
import dev.lumenmc.inventory.stash.data.StashConfig;
import dev.lumenmc.inventory.tidyup.logic.SlotScope;
import dev.lumenmc.inventory.tidyup.server.LockMasks;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.recipebook.PlaceRecipeHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.StackedItemContents;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.RecipeBookMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;

/**
 * Places a recipe book recipe taking the ingredients also from shulker boxes, backpacks and nearby containers. It does the
 * job of vanilla's {@code ServerPlaceRecipe}: items go straight from where they are into the grid, planned and moved in one
 * tick, so no free inventory slot is needed and nothing can be lost or copied. Whatever stays in the grid is returned by
 * vanilla when the window closes (to the inventory, or dropped at the player's feet).
 *
 * <p>Never used: locked slots, backpacks, mirrors, power items, items with data of their own, filled containers.
 */
public final class ShulkerCrafting {
    private ShulkerCrafting() {}

    /** @return null to let vanilla place the recipe (nothing outside the plain inventory is involved). */
    public static RecipeBookMenu.PostPlaceAction place(AbstractCraftingMenu menu, Inventory inventory, RecipeHolder<CraftingRecipe> recipe,
                                                      boolean useMaxItems, boolean allowDropping) {
        if (!(inventory.player instanceof ServerPlayer player) || player.isCreative() || player.containerMenu != menu) return null;
        CraftSettings settings = CraftModule.effective(player);
        if (!settings.enabled || recipe.value().placementInfo().isImpossibleToPlace()) return null;
        BackpackBridge.restoreHand(player);
        long locks = LockMasks.get(player.getUUID());
        List<ItemSource> sources = open(player, menu, settings, locks);
        List<Ingredient> ingredients = recipe.value().placementInfo().ingredients();
        if (locks == 0 && !outsideHelps(sources, settings, ingredients) && !protectedAtHand(inventory, ingredients)) return null;

        List<Slot> grid = menu.getInputGridSlots();
        boolean matches = recipe.value().matches(craftInput(menu), player.level());
        StackedItemContents available = contents(menu, sources, settings);
        if (!available.canCraft(recipe.value(), null)) {
            if (allowDropping || fitsBack(inventory, grid)) clear(menu, inventory);
            return RecipeBookMenu.PostPlaceAction.PLACE_GHOST_RECIPE;
        }
        int smallest = Integer.MAX_VALUE;
        int biggest = available.getBiggestCraftableStack(recipe.value(), null);
        if (matches) {
            for (Slot slot : grid) {
                ItemStack in = slot.getItem();
                if (in.isEmpty()) continue;
                if (Math.min(biggest, in.getMaxStackSize()) < in.getCount() + 1) return RecipeBookMenu.PostPlaceAction.NOTHING;
                smallest = Math.min(smallest, in.getCount());
            }
        }
        // a grid that already holds the recipe is topped up in place; anything else goes back to the inventory first
        if (!matches) {
            if (!allowDropping && !fitsBack(inventory, grid)) return RecipeBookMenu.PostPlaceAction.NOTHING;
            clear(menu, inventory);
            // returning the grid may have changed the inventory, boxes or backpack: look again with fresh views
            sources = open(player, menu, settings, locks);
            available = contents(menu, sources, settings);
            biggest = available.getBiggestCraftableStack(recipe.value(), null);
            // handed back into a locked slot, the ingredients may not count any more (asking for 0 crafts would "succeed")
            if (biggest < 1) return RecipeBookMenu.PostPlaceAction.PLACE_GHOST_RECIPE;
        }
        int amount = useMaxItems ? biggest : matches && smallest != Integer.MAX_VALUE ? smallest + 1 : 1;
        List<Holder<Item>> used = new ArrayList<>();
        if (!available.canCraft(recipe.value(), amount, used::add)) return RecipeBookMenu.PostPlaceAction.PLACE_GHOST_RECIPE;
        int cap = amount;
        for (Holder<Item> item : used) cap = Math.min(cap, item.components().getOrDefault(DataComponents.MAX_STACK_SIZE, 1));
        if (cap != amount) {
            used.clear();
            if (!available.canCraft(recipe.value(), cap, used::add)) return RecipeBookMenu.PostPlaceAction.NOTHING;
        }

        int target = cap;
        List<ItemSource> from = sources;
        PlaceRecipeHelper.placeRecipe(menu.getGridWidth(), menu.getGridHeight(), recipe.value(), recipe.value().placementInfo().slotsToIngredientIndex(),
                (ingredient, gridIndex, x, y) -> {
                    if (ingredient != -1) fill(grid.get(gridIndex), used.get(ingredient), target, from, settings);
                });
        inventory.setChanged();
        return RecipeBookMenu.PostPlaceAction.NOTHING;
    }

    private static void fill(Slot slot, Holder<Item> item, int target, List<ItemSource> sources, CraftSettings settings) {
        for (ItemSource source : sources) {
            for (int i = 0; i < source.size() && slot.getItem().getCount() < target; i++) {
                ItemStack in = source.get(i);
                ItemStack there = slot.getItem();
                if (in.isEmpty() || !in.is(item) || !usable(source, in, settings) || !there.isEmpty() && !ItemStack.isSameItemSameComponents(there, in)) {
                    continue;
                }
                ItemStack got = source.extract(i, target - there.getCount());
                if (got.isEmpty()) continue;
                if (there.isEmpty()) slot.set(got);
                else there.grow(got.getCount());
                slot.setChanged();
            }
        }
    }

    /** One {@link ItemSources#of} call for everything, so no two views of the same backpack are ever written. */
    static List<ItemSource> open(ServerPlayer player, AbstractCraftingMenu menu, CraftSettings settings, long locks) {
        EnumSet<ItemSource.Type> types = EnumSet.of(ItemSource.Type.INVENTORY);
        if (settings.inventoryShulkers) types.add(ItemSource.Type.INVENTORY_SHULKER);
        if (settings.backpack) types.add(ItemSource.Type.BACKPACK);
        if (settings.backpackShulkers) types.add(ItemSource.Type.BACKPACK_SHULKER);
        StashConfig stash = StashConfig.get();
        if (settings.containers && menu instanceof CraftingMenu && stash.enabled
                && !stash.disabledDimensions.contains(player.level().dimension().identifier().toString())) {
            types.add(ItemSource.Type.CONTAINER);
        }
        return ItemSources.of(player, types, i -> !SlotScope.isLocked(locks, i), stash.range, stash.containerTypes);
    }

    /** Items that are never spent by this mod: other mods' items built on vanilla ones, and anything holding other items. */
    public static boolean isProtected(ItemStack stack) {
        if (SpecialItems.carriesBackpack(stack) || !SpecialItems.mark(stack).isEmpty()) return true;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        // LumenOwnership only writes who an ordinary item belongs to; any other custom data makes it something of its own
        if (data != null && data.copyTag().keySet().stream().anyMatch(k -> !k.equals("lumenownership"))) return true;
        ItemContainerContents box = stack.get(DataComponents.CONTAINER);
        if (box != null && box.nonEmptyItems().iterator().hasNext() || stack.has(DataComponents.CONTAINER_LOOT)) return true;
        BundleContents bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
        return bundle != null && !bundle.isEmpty();
    }

    static boolean usable(ItemSource source, ItemStack stack, CraftSettings settings) {
        if (!Inventory.isUsableForCrafting(stack) || isProtected(stack)) return false;
        if (source.type() == ItemSource.Type.INVENTORY) return true;
        if (AutoRestock.excluded(settings.excludedItems, stack)) return false;
        return source.type() != ItemSource.Type.CONTAINER || !AutoRestock.excluded(StashConfig.get().blacklist, stack);
    }

    private static StackedItemContents contents(AbstractCraftingMenu menu, List<ItemSource> sources, CraftSettings settings) {
        StackedItemContents out = new StackedItemContents();
        for (ItemSource source : sources) {
            for (int i = 0; i < source.size(); i++) {
                ItemStack in = source.get(i);
                if (!in.isEmpty() && usable(source, in, settings)) out.accountStack(in);
            }
        }
        menu.fillCraftSlotsStackedContents(out);
        return out;
    }

    /** Everything usable outside the plain inventory, counted per item, for the client's recipe book. */
    static Map<Item, Integer> extras(List<ItemSource> sources, CraftSettings settings) {
        Map<Item, Integer> out = new LinkedHashMap<>();
        for (ItemSource source : sources) {
            if (source.type() == ItemSource.Type.INVENTORY) continue;
            for (int i = 0; i < source.size(); i++) {
                ItemStack in = source.get(i);
                if (!in.isEmpty() && usable(source, in, settings)) out.merge(in.getItem(), in.getCount(), Integer::sum);
            }
        }
        return out;
    }

    private static boolean outsideHelps(List<ItemSource> sources, CraftSettings settings, List<Ingredient> ingredients) {
        for (ItemSource source : sources) {
            if (source.type() == ItemSource.Type.INVENTORY) continue;
            for (int i = 0; i < source.size(); i++) {
                ItemStack in = source.get(i);
                if (!in.isEmpty() && usable(source, in, settings) && ingredients.stream().anyMatch(g -> g.test(in))) return true;
            }
        }
        return false;
    }

    /** Vanilla would happily spend a mirror as a compass: then this class places the recipe and skips it. */
    private static boolean protectedAtHand(Inventory inventory, List<Ingredient> ingredients) {
        for (ItemStack in : inventory.getNonEquipmentItems()) {
            if (!in.isEmpty() && Inventory.isUsableForCrafting(in) && isProtected(in) && ingredients.stream().anyMatch(g -> g.test(in))) return true;
        }
        return false;
    }

    private static net.minecraft.world.item.crafting.CraftingInput craftInput(AbstractCraftingMenu menu) {
        List<ItemStack> items = menu.getInputGridSlots().stream().map(Slot::getItem).toList();
        return net.minecraft.world.item.crafting.CraftingInput.of(menu.getGridWidth(), menu.getGridHeight(), items);
    }

    /** Whether the whole grid fits back into the inventory without dropping anything. */
    private static boolean fitsBack(Inventory inventory, List<Slot> grid) {
        List<ItemStack> copy = new ArrayList<>();
        for (ItemStack s : inventory.getNonEquipmentItems()) copy.add(s.copy());
        for (Slot slot : grid) {
            ItemStack rest = slot.getItem().copy();
            for (ItemStack s : copy) {
                if (rest.isEmpty()) break;
                if (!s.isEmpty() && ItemStack.isSameItemSameComponents(s, rest)) {
                    int n = Math.min(rest.getCount(), Math.max(0, s.getMaxStackSize() - s.getCount()));
                    s.grow(n);
                    rest.shrink(n);
                }
            }
            for (int i = 0; i < copy.size() && !rest.isEmpty(); i++) {
                if (copy.get(i).isEmpty()) {
                    copy.set(i, rest.copy());
                    rest.setCount(0);
                }
            }
            if (!rest.isEmpty()) return false;
        }
        return true;
    }

    private static void clear(AbstractCraftingMenu menu, Inventory inventory) {
        for (Slot slot : menu.getInputGridSlots()) {
            if (!slot.hasItem()) continue;
            ItemStack back = slot.getItem().copy();
            slot.set(ItemStack.EMPTY);
            inventory.placeItemBackInInventory(back, false, Prediction.SERVER_ONLY);
        }
        menu.getResultSlot().set(ItemStack.EMPTY);
    }
}
