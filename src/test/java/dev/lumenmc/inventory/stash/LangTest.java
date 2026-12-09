package dev.lumenmc.inventory.stash;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LangTest {
    @Test
    void clientsWithoutTheModGetRealText() {
        String en = Lang.text("en_us", "lumenstashrange.unload.done", 5, 1).getString();
        assertFalse(en.startsWith("lumenstashrange."), en);
        assertTrue(en.contains("5"), en);
        String es = Lang.text("es_es", "lumenstashrange.unload.chest_full").getString();
        assertEquals("El cofre no tiene lugar", es);
    }
}
