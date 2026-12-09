package dev.lumenmc.inventory.stash.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AssignLabelTest {
    @Test
    void longNamesStopBeforeTheFindButton() {
        int left = 100, width = 176, x = left + 20;
        int room = AssignLabel.room(left, width, x);
        String shown = AssignLabel.fit("A very long chest name that goes on and on", room, s -> s.length() * 6);
        assertTrue(shown.endsWith("..."));
        assertTrue(x + shown.length() * 6 <= left + width - AssignLabel.FIND_BUTTON, shown);
        assertEquals("Iron", AssignLabel.fit("Iron", room, s -> s.length() * 6));
    }
}
