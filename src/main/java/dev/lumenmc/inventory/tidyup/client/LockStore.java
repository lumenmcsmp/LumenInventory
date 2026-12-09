package dev.lumenmc.inventory.tidyup.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import net.minecraft.client.Minecraft;

/**
 * Locked player slots, kept per world (singleplayer) or server address, in config/lumentidyup-locks.json.
 * Slot numbers are player container slots: 0-8 hotbar, 9-35 rows, 40 offhand.
 */
public final class LockStore {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Map<String, TreeSet<Integer>> all;
    private static boolean loadFailed;

    private LockStore() {}

    private static Path file() { return dev.lumenmc.inventory.core.ConfigFiles.file("tidyup-locks.json"); }

    private static synchronized Map<String, TreeSet<Integer>> all() {
        if (all == null) {
            all = new TreeMap<>();
            try {
                if (Files.exists(file())) {
                    loadFailed = true;
                    Map<String, TreeSet<Integer>> m = GSON.fromJson(Files.readString(file()),
                            new TypeToken<TreeMap<String, TreeSet<Integer>>>() {}.getType());
                    if (m != null) all = m;
                    loadFailed = false;
                }
            } catch (Exception e) {
                // a broken file is left alone: we start empty and do not save until the next change
                dev.lumenmc.inventory.tidyup.TidyUpModule.LOGGER.error("Could not read {}", file(), e);
            }
        }
        return all;
    }

    /** World/server key for the current connection. */
    private static String key() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getSingleplayerServer() != null) return "sp:" + mc.getSingleplayerServer().getWorldData().getLevelName();
        if (mc.getCurrentServer() != null) return "mp:" + mc.getCurrentServer().ip.toLowerCase();
        return "other";
    }

    private static TreeSet<Integer> current() {
        Map<String, TreeSet<Integer>> map = all();
        TreeSet<Integer> set = map.get(key());
        if (set == null) map.put(key(), set = new TreeSet<>(map.getOrDefault("*", new TreeSet<>())));
        return set;
    }

    public static boolean isLocked(int containerSlot) {
        return current().contains(containerSlot);
    }

    /** Toggles a slot lock; returns the new state. */
    public static boolean toggle(int containerSlot) {
        TreeSet<Integer> set = current();
        boolean now = set.add(containerSlot);
        if (!now) set.remove(containerSlot);
        save();
        sync();
        return now;
    }

    public static void clear() {
        current().clear();
        save();
        sync();
    }

    /** Tells a server with LumenTidyUp which slots are locked (its automatic refill respects them). */
    public static void sync() {
        if (Minecraft.getInstance().getConnection() != null
                && net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.canSend(dev.lumenmc.inventory.tidyup.net.LocksSync.TYPE)) {
            net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new dev.lumenmc.inventory.tidyup.net.LocksSync(mask()));
        }
    }

    /** Bit i = container slot i locked; offhand (40) is bit 36. Sent with every request. */
    public static long mask() {
        long m = 0;
        for (int s : current()) {
            int bit = s == 40 ? 36 : s;
            if (bit >= 0 && bit < 64) m |= 1L << bit;
        }
        return m;
    }

    private static synchronized void save() {
        try {
            Map<String, TreeSet<Integer>> data = all();
            if (loadFailed) {
                dev.lumenmc.inventory.tidyup.logic.BrokenFile.preserve(file());
                loadFailed = false;
            }
            Files.writeString(file(), GSON.toJson(data));
        } catch (Exception e) {
            dev.lumenmc.inventory.tidyup.TidyUpModule.LOGGER.error("Could not save locks", e);
        }
    }
}
