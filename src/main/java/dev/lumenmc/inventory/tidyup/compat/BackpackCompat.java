package dev.lumenmc.inventory.tidyup.compat;

import com.mojang.datafixers.util.Pair;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Traveler's Backpack support by reflection (no compile dependency, no fork). In a backpack menu only the storage
 * slots are sorted/moved; slots the player marked unsortable or reserved (memory) in the backpack settings are left
 * alone. Works the same on client and server. If anything about the mod's classes is not as expected, the backpack
 * side is skipped instead of guessing.
 */
public final class BackpackCompat {
    private static final String MENU = "com.tiviacz.travelersbackpack.inventory.menu.AbstractBackpackMenu";
    private static final String STORAGE_SLOT = "com.tiviacz.travelersbackpack.inventory.menu.slot.BackpackSlotItemHandler";
    private static final String HANDLER_SLOT = "com.tiviacz.travelersbackpack.inventory.menu.slot.SlotItemHandler";

    private static boolean warned;

    private BackpackCompat() {}

    private static Class<?> findInChain(Class<?> c, String name) {
        for (; c != null; c = c.getSuperclass()) if (c.getName().equals(name)) return c;
        return null;
    }

    public static boolean isBackpackMenu(AbstractContainerMenu menu) {
        return findInChain(menu.getClass(), MENU) != null || dev.lumenmc.inventory.core.backpack.BackpackBridge.isBackpackMenu(menu);
    }

    /** Keeps only sortable backpack storage slots when the menu is a backpack menu; other menus pass through. */
    public static List<Slot> filter(AbstractContainerMenu menu, List<Slot> other) {
        Class<?> menuClass = findInChain(menu.getClass(), MENU);
        if (menuClass == null) return other;
        try {
            Set<Integer> protectedIdx = protectedIndexes(menu, menuClass);
            List<Slot> out = new ArrayList<>();
            for (Slot s : other) {
                if (findInChain(s.getClass(), STORAGE_SLOT) == null) continue; // tools, upgrades, crafting, fluids...
                if (protectedIdx.contains(handlerIndex(s))) continue;
                out.add(s);
            }
            return out;
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (!warned) {
                warned = true;
                dev.lumenmc.inventory.tidyup.TidyUpModule.LOGGER.warn("Traveler's Backpack changed internally; LumenInventory skips backpack menus", e);
            }
            return List.of();
        }
    }

    private static Set<Integer> protectedIndexes(AbstractContainerMenu menu, Class<?> menuClass) throws ReflectiveOperationException {
        Object wrapper = menuClass.getMethod("getWrapper").invoke(menu);
        Set<Integer> idx = new HashSet<>();
        Method unsortable = wrapper.getClass().getMethod("getUnsortableSlots");
        for (Object o : (List<?>) unsortable.invoke(wrapper)) idx.add((Integer) o);
        Method memory = wrapper.getClass().getMethod("getMemorySlots");
        for (Object o : (List<?>) memory.invoke(wrapper)) {
            @SuppressWarnings("unchecked")
            Pair<Integer, Pair<ItemStack, Boolean>> p = (Pair<Integer, Pair<ItemStack, Boolean>>) o;
            idx.add(p.getFirst());
        }
        return idx;
    }

    /** Index of the slot inside the backpack's item handler (the mod's own field, not the menu slot number). */
    private static int handlerIndex(Slot slot) throws ReflectiveOperationException {
        Class<?> c = findInChain(slot.getClass(), HANDLER_SLOT);
        if (c == null) return -1;
        Field f = c.getDeclaredField("index");
        f.setAccessible(true);
        return f.getInt(slot);
    }
}
