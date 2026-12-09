package dev.lumenmc.inventory.core.backpack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * Which slots of a LumenBackpacks window may be sorted or moved. Pure, so it is unit tested without the mod: the
 * window's storage slots are container indexes {@code 0..storageMax-1}; the power slot and the tool slot come after
 * that and have their own rules, so they are never touched.
 */
public final class BackpackSlots {
    private BackpackSlots() {}

    public static boolean isStorage(int containerSlot, int storageMax) {
        return containerSlot >= 0 && containerSlot < storageMax;
    }

    /** Keeps only the storage slots, in order. */
    public static <S> List<S> storageOnly(List<S> slots, ToIntFunction<S> containerSlot, int storageMax) {
        List<S> out = new ArrayList<>();
        for (S s : slots) if (isStorage(containerSlot.applyAsInt(s), storageMax)) out.add(s);
        return out;
    }
}
