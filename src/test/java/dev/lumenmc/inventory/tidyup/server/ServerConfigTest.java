package dev.lumenmc.inventory.tidyup.server;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.Gson;
import org.junit.jupiter.api.Test;

class ServerConfigTest {
    @Test
    void nullListAndAbsurdCooldownAreFixed() {
        ServerConfig c = new Gson().fromJson("{\"blockedMenus\":null,\"cooldownTicks\":-7}", ServerConfig.class);
        assertNull(c.blockedMenus); // what the file really produces
        c.sanitize();
        assertNotNull(c.blockedMenus);
        assertEquals(0, c.cooldownTicks);
        c = new Gson().fromJson("{\"cooldownTicks\":100000,\"blockedMenus\":[null,\"a.B\"]}", ServerConfig.class);
        c.sanitize();
        assertEquals(200, c.cooldownTicks);
        assertEquals(java.util.List.of("a.B"), c.blockedMenus);
    }

    @Test
    void partialFileKeepsDefaultsForTheRest() {
        ServerConfig c = new Gson().fromJson("{\"enabled\":false}", ServerConfig.class);
        c.sanitize();
        assertFalse(c.enabled);
        assertEquals(2, c.cooldownTicks);
        assertTrue(c.backpackRefill);
        assertFalse(c.blockedMenus.isEmpty());
    }
}
