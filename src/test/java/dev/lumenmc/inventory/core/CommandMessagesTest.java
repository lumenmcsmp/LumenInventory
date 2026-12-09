package dev.lumenmc.inventory.core;

import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lumenmc.inventory.chest.data.ModConfig;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class CommandMessagesTest {
    @Test
    void everyConfigEditorMessageIsTranslated() throws Exception {
        ModConfig c = new ModConfig();
        List<String> keys = new ArrayList<>(List.of(ConfigEditor.set(c, "nope", "1").key()));
        for (String option : ConfigEditor.options(ModConfig.class)) keys.add(ConfigEditor.set(c, option, "???").key());
        for (String lang : new String[]{"en_us", "es_ar"}) {
            String text = Files.readString(Path.of("src/main/resources/assets/lumeninventory/lang/" + lang + ".json"));
            for (String key : keys) assertTrue(text.contains("\"lumeninventory.cmd." + key + "\""), lang + " " + key);
        }
    }

    @Test
    void commandsHaveNoHardcodedSentences() throws Exception {
        try (var files = Files.walk(Path.of("src/main/java"))) {
            for (Path p : files.filter(f -> f.toString().endsWith("Commands.java") || f.toString().endsWith("RestockModule.java")
                    || f.toString().endsWith("CraftModule.java")).toList()) {
                assertTrue(!Files.readString(p).matches("(?s).*Component\\.literal\\(\\s*(ok \\? )?\"[A-Z<][^\"]* .*"), p.toString());
            }
        }
    }
}
