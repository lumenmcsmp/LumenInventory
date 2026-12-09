package dev.lumenmc.inventory.stash;

import dev.lumenmc.inventory.stash.client.ClientConfig;
import dev.lumenmc.inventory.stash.data.StashConfig;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PrefsDefaultsTest {
    @Test
    void serverDefaultAppliesOnlyToPlayersWhoNeverChose() {
        StashConfig cfg = new StashConfig();
        assertTrue(StashPrefs.resolve(null, cfg).backpack(), "stock behaviour: the backpack is used");
        cfg.ignoreBackpackByDefault = true;
        assertFalse(StashPrefs.resolve(null, cfg).backpack());
        assertFalse(StashPrefs.resolve(new StashPrefs.Saved(), cfg).backpack());
        StashPrefs.Saved chose = new StashPrefs.Saved();
        chose.backpack = true;
        assertTrue(StashPrefs.resolve(chose, cfg).backpack(), "a player's own choice beats the default");
        cfg.ignoreBackpackByDefault = false;
        chose.backpack = false;
        assertFalse(StashPrefs.resolve(chose, cfg).backpack());
    }

    @Test
    void clientOnlySendsChoicesItMade() {
        ClientConfig c = new ClientConfig();
        assertTrue(c.showPanelButton, "panel button visible by default");
        assertFalse(c.sendsPrefs(), "an untouched client lets the server default decide");
        c.stackBackpack = false;
        assertTrue(c.sendsPrefs());
        c.stackBackpack = true;
        c.prefsChosen = true;
        assertTrue(c.sendsPrefs());
    }
}
