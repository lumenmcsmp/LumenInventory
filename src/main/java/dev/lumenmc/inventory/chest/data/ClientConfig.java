package dev.lumenmc.inventory.chest.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.lumenmc.inventory.chest.group.GroupMode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Per-player panel settings at config/lumeninventory/chesttoshulker-client.json. */
public class ClientConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static ClientConfig instance = new ClientConfig();

    public enum Language { AUTO, ENGLISH, SPANISH }

    public GroupMode mode = GroupMode.PER_ITEM;
    /** Search radius in blocks (the server caps it). */
    public int radius = 8;
    /** Put leftovers into any shulker with room when no shulker is left for their group. */
    public boolean mixOverflow = false;
    /** Only move these (empty = everything). Entries like minecraft:stone or #minecraft:logs. */
    public String include = "";
    /** Never move these. */
    public String exclude = "";
    public Language language = Language.AUTO;
    /** Show the result toast when a run ends. */
    public boolean showToast = true;

    public static ClientConfig get() {
        return instance;
    }

    public static void load() {
        Path file = dev.lumenmc.inventory.core.ConfigFiles.file("chesttoshulker-client.json");
        try {
            if (Files.exists(file)) {
                ClientConfig loaded = GSON.fromJson(Files.readString(file), ClientConfig.class);
                if (loaded != null) instance = loaded;
            }
        } catch (IOException | RuntimeException e) {
            instance = new ClientConfig();
        }
        if (instance.mode == null) instance.mode = GroupMode.PER_ITEM;
        if (instance.include == null) instance.include = "";
        if (instance.exclude == null) instance.exclude = "";
        if (instance.language == null) instance.language = Language.AUTO;
        instance.radius = Math.max(1, Math.min(instance.radius, 48));
    }

    public static void save() {
        try {
            Files.writeString(dev.lumenmc.inventory.core.ConfigFiles.file("chesttoshulker-client.json"), GSON.toJson(instance));
        } catch (IOException e) {
            // Losing a UI preference is not worth crashing for.
        }
    }
}
