package dev.lumenmc.inventory.autoshulker.logic;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Which items may be auto-stored. Entries are item ids ("minecraft:stone") or item tags ("#minecraft:logs").
 * OFF = everything is allowed (the pre-0.3.0 behaviour), ALLOW = only listed, DENY = everything but listed.
 */
public final class ItemFilter {
    public static final int OFF = 0, ALLOW = 1, DENY = 2;
    /** Hard cap on entries per player, also enforced by the server. */
    public static final int MAX_ENTRIES = 200;
    /** Longest entry the wire format takes (PrefsPayload.writeUtf limit); longer ones are dropped so the client never fails to send. */
    public static final int MAX_ID_LENGTH = 128;
    public static final ItemFilter NONE = new ItemFilter(OFF, List.of());

    private final int mode;
    private final List<String> entries;
    private final Set<String> items = new LinkedHashSet<>();
    private final List<TagKey<Item>> tags = new ArrayList<>();

    public ItemFilter(int mode, List<String> raw) {
        this.mode = mode >= ALLOW && mode <= DENY ? mode : OFF;
        this.entries = sanitize(raw, MAX_ENTRIES);
        for (String e : entries) {
            if (e.startsWith("#")) tags.add(TagKey.create(Registries.ITEM, Identifier.parse(e.substring(1))));
            else items.add(e);
        }
    }

    public int mode() { return mode; }

    public List<String> entries() { return entries; }

    /** A copy keeping only the first {@code max} entries. */
    public ItemFilter limited(int max) {
        return entries.size() <= max ? this : new ItemFilter(mode, entries.subList(0, Math.max(0, max)));
    }

    /** Canonical form: trimmed, lower case, valid ids only, no duplicates, at most {@code max} entries. */
    public static List<String> sanitize(List<String> raw, int max) {
        Set<String> out = new LinkedHashSet<>();
        if (raw != null) for (String s : raw) {
            if (out.size() >= max) break;
            String c = canonical(s);
            if (c != null) out.add(c);
        }
        return List.copyOf(out);
    }

    /** "stone" becomes "minecraft:stone", "#logs" becomes "#minecraft:logs"; null if it is not a valid id. */
    public static String canonical(String s) {
        if (s == null) return null;
        String t = s.trim().toLowerCase(java.util.Locale.ROOT);
        boolean tag = t.startsWith("#");
        String body = tag ? t.substring(1) : t;
        if (body.isEmpty() || body.endsWith(":") || t.length() > MAX_ID_LENGTH) return null;
        Identifier id = Identifier.tryParse(body);
        return id == null ? null : (tag ? "#" : "") + id;
    }

    public boolean matches(ItemStack s) {
        if (s.isEmpty()) return false;
        if (items.contains(BuiltInRegistries.ITEM.getKey(s.getItem()).toString())) return true;
        for (TagKey<Item> t : tags) if (s.is(t)) return true;
        return false;
    }

    /** May this stack be auto-stored under this filter? */
    public boolean allows(ItemStack s) {
        return switch (mode) {
            // A listed base item does not allow a mirror or power item built on it; a deny entry still protects it.
            case ALLOW -> !dev.lumenmc.inventory.core.SpecialItems.isOwnType(s) && matches(s);
            case DENY -> !matches(s);
            default -> true;
        };
    }

    @Override
    public boolean equals(Object o) { return o instanceof ItemFilter f && f.mode == mode && f.entries.equals(entries); }

    @Override
    public int hashCode() { return 31 * mode + entries.hashCode(); }
}
