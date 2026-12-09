package dev.lumenmc.inventory.chest.filter;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Matches stacks against entries like {@code minecraft:diamond} or {@code #minecraft:logs}.
 * Invalid entries are ignored. Entries without a namespace default to {@code minecraft}.
 */
public final class ItemMatcher {
    public static final ItemMatcher NONE = new ItemMatcher(Set.of(), List.of());
    private static final int MAX_ENTRIES = 64;

    private final Set<String> ids;
    private final List<TagKey<Item>> tags;

    private ItemMatcher(Set<String> ids, List<TagKey<Item>> tags) {
        this.ids = ids;
        this.tags = tags;
    }

    public static ItemMatcher parse(Iterable<String> entries) {
        Set<String> ids = new HashSet<>();
        List<TagKey<Item>> tags = new ArrayList<>();
        int n = 0;
        for (String raw : entries) {
            if (raw == null || n++ >= MAX_ENTRIES) continue;
            String e = raw.trim();
            if (e.isEmpty()) continue;
            boolean tag = e.startsWith("#");
            Identifier id = Identifier.tryParse(tag ? e.substring(1) : e);
            if (id == null) continue;
            if (tag) tags.add(TagKey.create(Registries.ITEM, id));
            else ids.add(id.toString());
        }
        return new ItemMatcher(ids, tags);
    }

    /** Splits a comma/space separated user string and parses it. */
    public static ItemMatcher parseString(String s) {
        if (s == null || s.isBlank()) return NONE;
        return parse(List.of(s.split("[,;\\s]+")));
    }

    public boolean isEmpty() {
        return ids.isEmpty() && tags.isEmpty();
    }

    public boolean matches(ItemStack stack) {
        if (isEmpty()) return false;
        if (!ids.isEmpty() && ids.contains(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString())) return true;
        for (TagKey<Item> t : tags) {
            if (stack.is(t)) return true;
        }
        return false;
    }
}
