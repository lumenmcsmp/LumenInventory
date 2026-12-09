package dev.lumenmc.inventory.tidyup.logic;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class MenuPolicyTest {
    @Test
    void defaultsShowEverything() {
        MenuPolicy p = new MenuPolicy();
        for (Op op : Op.values()) {
            assertTrue(p.keyAllowed(op));
            assertTrue(p.buttonShown(op));
        }
        assertFalse(p.isBlocked());
    }

    @Test
    void keybindOnlyHidesButton() {
        MenuPolicy p = new MenuPolicy();
        p.set(Op.SORT, MenuPolicy.Mode.KEYBIND);
        assertTrue(p.keyAllowed(Op.SORT));
        assertFalse(p.buttonShown(Op.SORT));
    }

    @Test
    void blockedBlocksAll() {
        MenuPolicy p = MenuPolicy.blocked();
        assertTrue(p.isBlocked());
        for (Op op : Op.values()) assertFalse(p.keyAllowed(op));
    }
}
