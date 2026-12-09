package dev.lumenmc.inventory.core.backpack;

import dev.lumenmc.inventory.core.SpecialItems;
import dev.lumenmc.inventory.core.source.ItemSource;
import java.util.List;
import java.util.function.Supplier;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * The one door to the optional LumenBackpacks mod. This class never mentions the mod's types: every call checks that it is
 * loaded and only then goes to {@link BackpackImpl}, the only class that references it. Without the mod nothing changes.
 */
public final class BackpackBridge {
    private static final boolean PRESENT = FabricLoader.getInstance().isModLoaded("lumenbackpacks");
    /** Cleared for good the first time the installed LumenBackpacks turns out not to match the API we were built against. */
    private static volatile boolean loaded = PRESENT;

    private BackpackBridge() {}

    public static boolean loaded() {
        return loaded;
    }

    /**
     * A different LumenBackpacks version surfaces as a LinkageError (an Error that would escape a packet handler or the server
     * tick): the integration then switches itself off with one warning and {@code fallback} is returned.
     */
    private static <T> T guard(Supplier<T> call, T fallback) {
        if (!loaded) return fallback;
        return LinkageGuard.call(call, fallback, e -> {
            loaded = false;
            org.slf4j.LoggerFactory.getLogger("lumeninventory").warn(
                    "The installed LumenBackpacks does not match what LumenInventory was built for (0.6.0 needed); backpack support is switched off", e);
        });
    }

    public static boolean isBackpackMenu(AbstractContainerMenu menu) {
        return guard(() -> BackpackImpl.isBackpackMenu(menu), false);
    }

    /**
     * In a LumenBackpacks window (server side) returns slots over the backpack's WHOLE storage, scrolled out rows included, and
     * never the buttons, tool, upgrade or ability slots; other menus pass through. If the installed mod does not match, this
     * one call returns nothing rather than guessing which slots are safe.
     */
    public static List<Slot> filter(AbstractContainerMenu menu, List<Slot> other) {
        return loaded ? guard(() -> BackpackImpl.filter(menu, other), List.<Slot>of()) : other;
    }

    /** Whether {@code slot} is one of the storage slots {@link #filter} builds over an open backpack. */
    public static boolean isStorage(Slot slot) {
        return guard(() -> BackpackImpl.isStorage(slot), false);
    }

    /**
     * Whether {@code slot} may come to hold {@code stack} without taking the backpack over its size cap. Always true for slots
     * that are not backpack storage. Only for items that ADD to the backpack: rearranging what is inside never asks.
     */
    public static boolean fitsSize(Slot slot, ItemStack stack) {
        return guard(() -> BackpackImpl.fitsSize(slot, stack), true);
    }

    /** After an operation in a backpack window: resends the full window state. No-op elsewhere. */
    public static void resync(AbstractContainerMenu menu) {
        guard(() -> {
            BackpackImpl.resync(menu);
            return null;
        }, null);
    }

    /**
     * One backpack per player: must be asked before this mod writes a stack into a player's slots. {@code leaving} is the
     * source stack of the move. A refusal also tells the player why.
     */
    public static boolean mayAcquire(Player player, ItemStack incoming, ItemStack leaving) {
        if (!SpecialItems.isBackpack(incoming)) return true;
        return guard(() -> BackpackImpl.mayAcquire(player, incoming, leaving), true);
    }

    /**
     * LumenBackpacks' AutoSwitch can have a backpack tool on loan in the player's hand, with what they held waiting in the tool
     * slot. Call this before moving hotbar items (from a packet, a command or the tick) so the loan is undone first.
     */
    public static void restoreHand(ServerPlayer player) {
        guard(() -> {
            BackpackImpl.restoreHand(player);
            return null;
        }, null);
    }

    /** The hotbar slot holding a tool on loan from a backpack, or -1. */
    public static int loanSlot(ServerPlayer player) {
        return guard(() -> BackpackImpl.loanSlot(player), -1);
    }

    /**
     * Sources over every backpack the player has (worn one first): their storage, then the shulker boxes inside them. Both come
     * from the same views, so taking from one never overwrites what was taken from the other.
     */
    public static List<ItemSource> sources(ServerPlayer player, boolean storage, boolean shulkers) {
        return guard(() -> BackpackImpl.sources(player, storage, shulkers), List.<ItemSource>of());
    }

    /** The shulker boxes inside the player's backpacks as destinations, or null without the mod. */
    public static BackpackShulkers shulkers(ServerPlayer player) {
        return guard(() -> BackpackImpl.shulkers(player), null);
    }
}
