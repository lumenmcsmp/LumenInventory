package dev.lumenmc.inventory.oneclick.stonecutter;

import dev.lumenmc.inventory.oneclick.item.OneClickItemStack;

import java.util.function.Predicate;

public record OneClickStonecutterRecipe(OneClickItemStack result, Predicate<OneClickItemStack> ingredient) {
   public static OneClickStonecutterRecipe EMPTY = new OneClickStonecutterRecipe(OneClickItemStack.EMPTY, _ -> false);
}
