package dev.lumenmc.inventory.chest;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.*;

/** The translation files must agree and carry the keys the game itself looks up (no Minecraft classes needed). */
class LangFilesTest {
    private static Map<String, String> read(String code) throws Exception {
        try (InputStream in = LangFilesTest.class.getResourceAsStream("/assets/lumeninventory/lang/" + code + ".json")) {
            assertNotNull(in, code);
            return new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), new TypeToken<Map<String, String>>() {
            }.getType());
        }
    }

    @Test
    void bothLanguagesHaveTheSameKeys() throws Exception {
        assertEquals(new TreeSet<>(read("en_us").keySet()), new TreeSet<>(read("es_ar").keySet()));
    }

    @Test
    void keyAndCategoryNamesUseTheKeysMinecraftLooksUp() throws Exception {
        // KeyMapping.Category.register(lumeninventory:main) is shown through "key.category.<namespace>.<path>"
        for (String code : new String[]{"en_us", "es_ar"}) {
            Map<String, String> m = read(code);
            assertTrue(m.containsKey("key.category.lumeninventory.main"), code + " lacks the keybind category name");
            assertTrue(m.containsKey("key.lumenchesttoshulker.run"), code);
            assertTrue(m.containsKey("key.lumenchesttoshulker.panel"), code);
        }
    }
}
