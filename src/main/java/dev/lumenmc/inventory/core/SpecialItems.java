package dev.lumenmc.inventory.core;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;

/**
 * Items other mods build on a vanilla base, recognised by {@code minecraft:custom_data} only (no dependency on those mods):
 * LumenBackpacks backpacks and power items, LumenMirror mirrors and place markers.
 */
public final class SpecialItems {
    private SpecialItems() {}

    private static CompoundTag data(ItemStack s) {
        CustomData d = s.get(DataComponents.CUSTOM_DATA);
        return d == null ? null : d.copyTag();
    }

    public static boolean isBackpack(ItemStack s) {
        CompoundTag t = data(s);
        return t != null && t.getStringOr("lumenbackpacks", "").equals("backpack");
    }

    /** A backpack, or a container item or bundle with one somewhere inside: never goes into a shulker. */
    public static boolean carriesBackpack(ItemStack s) {
        return carriesBackpack(s, 0);
    }

    private static boolean carriesBackpack(ItemStack s, int depth) {
        if (s.isEmpty()) return false;
        if (isBackpack(s)) return true;
        if (depth > 4) return true; // absurdly deep: refuse
        ItemContainerContents box = s.get(DataComponents.CONTAINER);
        if (box != null && box.nonEmptyItemCopyStream().anyMatch(in -> carriesBackpack(in, depth + 1))) return true;
        BundleContents bundle = s.get(DataComponents.BUNDLE_CONTENTS);
        return bundle != null && bundle.itemCopies().anyMatch(in -> carriesBackpack(in, depth + 1));
    }

    /** A backpack, mirror, marker or power item, or a container item or bundle with one inside: a quick stack never moves it. */
    public static boolean isProtected(ItemStack s) {
        return isProtected(s, 0);
    }

    private static boolean isProtected(ItemStack s, int depth) {
        if (s.isEmpty()) return false;
        if (isBackpack(s) || isOwnType(s)) return true;
        if (depth > 4) return true; // absurdly deep: refuse
        ItemContainerContents box = s.get(DataComponents.CONTAINER);
        if (box != null && box.nonEmptyItemCopyStream().anyMatch(in -> isProtected(in, depth + 1))) return true;
        BundleContents bundle = s.get(DataComponents.BUNDLE_CONTENTS);
        return bundle != null && bundle.itemCopies().anyMatch(in -> isProtected(in, depth + 1));
    }

    /** The mark that makes a stack a type of its own ({@code lumenbackpacks=...} or {@code lumenmirror=...}), or "". */
    public static String mark(ItemStack s) {
        CompoundTag t = data(s);
        if (t == null) return "";
        for (String key : new String[]{"lumenbackpacks", "lumenmirror"}) {
            if (t.contains(key)) return key + "=" + t.getStringOr(key, "");
        }
        return "";
    }

    /** The own type of a mirror, marker or power item (not a backpack), or null for ordinary stacks. */
    public static String ownType(ItemStack s) {
        String m = mark(s);
        return m.startsWith("lumenmirror=") || m.startsWith("lumenbackpacks=power_") ? m : null;
    }

    public static boolean isOwnType(ItemStack s) {
        return ownType(s) != null;
    }
}
