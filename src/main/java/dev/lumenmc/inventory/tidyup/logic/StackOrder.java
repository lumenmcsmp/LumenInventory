package dev.lumenmc.inventory.tidyup.logic;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import java.util.Comparator;
import java.util.ArrayList;

/** Shared by server and client fallback so both sides produce the same layout. */
public final class StackOrder {
    private StackOrder() {}

    /** Merge equal stacks into full stacks plus one remainder, keeping first-seen order. */
    public static List<ItemStack> merge(List<ItemStack> in) {
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack st : in) {
            int left = st.getCount();
            for (ItemStack o : out) {
                if (left == 0) break;
                if (ItemStack.isSameItemSameComponents(o, st) && o.getCount() < o.getMaxStackSize()) {
                    int add = Math.min(left, o.getMaxStackSize() - o.getCount());
                    o.grow(add);
                    left -= add;
                }
            }
            if (left > 0) out.add(st.copyWithCount(left));
        }
        return out;
    }

    public static Comparator<ItemStack> comparator(SortOrder order, ToIntFunction<Item> creativeRank,
                                                   List<ItemStack> all, List<String> start, List<String> end, List<String> rules) {
        Map<Item, Long> totals = new HashMap<>();
        for (ItemStack s : all) totals.merge(s.getItem(), (long) s.getCount(), Long::sum);
        Comparator<ItemStack> creative = Comparator.comparingInt(s -> creativeRank.applyAsInt(s.getItem()));
        Comparator<ItemStack> base = switch (order) {
            case CREATIVE -> creative;
            case QUANTITY -> Comparator.<ItemStack>comparingLong(s -> -totals.getOrDefault(s.getItem(), 0L)).thenComparing(creative);
            case ALPHABET -> Comparator.comparing((ItemStack s) -> s.getHoverName().getString().toLowerCase());
            case RAW_ID -> Comparator.comparingInt(s -> BuiltInRegistries.ITEM.getId(s.getItem()));
            case CUSTOM -> {
                RuleSet rs = new RuleSet(rules);
                yield Comparator.comparingInt(rs::rank);
            }
        };
        base = base.thenComparing(creative).thenComparing(Comparator.comparingInt(ItemStack::getCount).reversed());
        Comparator<ItemStack> group = Comparator.comparingInt(s -> {
            String id = BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
            int si = start.indexOf(id);
            if (si >= 0) return -1_000_000 + si;
            int ei = end.indexOf(id);
            return ei >= 0 ? 1_000_000 + ei : 0;
        });
        return group.thenComparing(base);
    }
}
