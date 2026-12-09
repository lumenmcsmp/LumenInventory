package dev.lumenmc.inventory.tidyup.logic;

import java.util.TreeSet;

/** Per-menu-class client policy: what each operation may do and which slots are left alone. */
public final class MenuPolicy {
    public enum Mode { KEYBIND_BUTTON, KEYBIND, NONE }

    public Mode sort = Mode.KEYBIND_BUTTON;
    public Mode fill = Mode.KEYBIND_BUTTON;
    public Mode restock = Mode.KEYBIND_BUTTON;
    public Mode transfer = Mode.KEYBIND_BUTTON;
    public Mode toShulkers = Mode.KEYBIND_BUTTON;
    /** Sort the container side right after the menu opens. */
    public boolean autoSort = false;
    /** Menu slot indexes (not container indexes) that sort/move never touch. */
    public TreeSet<Integer> ignoredSlots = new TreeSet<>();

    public static MenuPolicy blocked() {
        MenuPolicy p = new MenuPolicy();
        p.sort = p.fill = p.restock = p.transfer = p.toShulkers = Mode.NONE;
        return p;
    }

    public Mode of(Op op) {
        return switch (op) {
            case SORT -> sort;
            case STACK_FILL -> fill;
            case RESTOCK -> restock;
            case TRANSFER -> transfer;
            case TO_SHULKERS -> toShulkers;
        };
    }

    public void set(Op op, Mode m) {
        switch (op) {
            case SORT -> sort = m;
            case STACK_FILL -> fill = m;
            case RESTOCK -> restock = m;
            case TRANSFER -> transfer = m;
            case TO_SHULKERS -> toShulkers = m;
        }
    }

    /** Keybind and middle-click may run the op. */
    public boolean keyAllowed(Op op) { return of(op) != Mode.NONE; }

    public boolean buttonShown(Op op) { return of(op) == Mode.KEYBIND_BUTTON; }

    public boolean isBlocked() {
        return sort == Mode.NONE && fill == Mode.NONE && restock == Mode.NONE && transfer == Mode.NONE && toShulkers == Mode.NONE;
    }
}
