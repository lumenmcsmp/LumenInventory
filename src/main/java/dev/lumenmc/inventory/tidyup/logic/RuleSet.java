package dev.lumenmc.inventory.tidyup.logic;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Ordered rules; an item's rank is the index of the first rule it matches (no match = last). */
public final class RuleSet {
    private final List<Rule> rules = new ArrayList<>();
    private final List<TagKey<Item>> tags = new ArrayList<>();

    public RuleSet(List<String> texts) {
        for (String t : texts) {
            Rule r = Rule.parse(t);
            if (r == null) continue;
            TagKey<Item> tag = null;
            if (r.kind() == Rule.Kind.TAG) {
                Identifier id = Identifier.tryParse(r.value());
                if (id == null) continue;
                tag = TagKey.create(Registries.ITEM, id);
            }
            rules.add(r);
            tags.add(tag);
        }
    }

    public int rank(ItemStack stack) {
        Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        for (int i = 0; i < rules.size(); i++) {
            Rule r = rules.get(i);
            boolean hit = switch (r.kind()) {
                case ITEM -> id.toString().equals(r.value());
                case MOD -> id.getNamespace().equals(r.value());
                case TAG -> stack.is(tags.get(i));
            };
            if (hit) return i;
        }
        return rules.size();
    }
}
