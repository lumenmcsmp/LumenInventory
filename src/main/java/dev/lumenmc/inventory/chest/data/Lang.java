package dev.lumenmc.inventory.chest.data;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Translations that follow the mod's own language setting instead of the game language, so the GUI can be switched
 * between English and Spanish from the options screen. Reads the same lang files Minecraft would.
 */
public final class Lang {
    private static final Map<String, Map<String, String>> CACHE = new HashMap<>();

    private Lang() {
    }

    /** The lang file code for the current setting. */
    public static String code() {
        return switch (ClientConfig.get().language) {
            case ENGLISH -> "en_us";
            case SPANISH -> "es_ar";
            case AUTO -> {
                String game = Minecraft.getInstance().options.languageCode;
                yield game != null && game.startsWith("es") ? "es_ar" : "en_us";
            }
        };
    }

    public static String s(String name, Object... args) {
        // this module's texts are all under its own prefix in the shared lang file
        String key = name.startsWith("lumenchesttoshulker.") || name.startsWith("key.") ? name : "lumenchesttoshulker." + name;
        String text = load(code()).get(key);
        if (text == null) text = load("en_us").getOrDefault(key, key);
        try {
            return args.length == 0 ? text : String.format(text, args);
        } catch (RuntimeException e) {
            return text;
        }
    }

    public static Component t(String key, Object... args) {
        return Component.literal(s(key, args));
    }

    private static Map<String, String> load(String code) {
        return CACHE.computeIfAbsent(code, c -> {
            String path = "/assets/lumeninventory/lang/" + c + ".json";
            try (InputStream in = Lang.class.getResourceAsStream(path)) {
                if (in == null) return Map.of();
                return new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8),
                        new TypeToken<Map<String, String>>() {
                        }.getType());
            } catch (IOException | RuntimeException e) {
                return Map.of();
            }
        });
    }
}
