package dev.lumenmc.inventory.stash;

import com.google.gson.Gson;
import net.minecraft.network.chat.Component;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Server messages. A client without the mod has no lang file and would show the raw key, so every message carries a
 * fallback in the player's language (any {@code es_*} is Spanish). Clients with the mod translate the key as usual.
 */
public final class Lang {
    private static final Map<?, ?> EN = read("en_us");
    private static final Map<?, ?> ES = read("es_ar");

    private Lang() {
    }

    public static Component text(String language, String key, Object... args) {
        Map<?, ?> table = language != null && language.startsWith("es") ? ES : EN;
        return Component.translatableWithFallback(key, table.get(key) instanceof String s ? s : null, args);
    }

    private static Map<?, ?> read(String name) {
        try (InputStream in = Lang.class.getResourceAsStream("/assets/lumeninventory/lang/" + name + ".json");
             Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return new Gson().fromJson(r, Map.class);
        } catch (Exception e) {
            StashModule.LOGGER.error("Could not read the {} texts", name, e);
            return Map.of();
        }
    }
}
