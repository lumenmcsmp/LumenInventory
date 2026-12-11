package dev.lumenmc.inventory.tracker.client;

import dev.lumenmc.inventory.LumenInventory;
import dev.lumenmc.inventory.tracker.logic.ContainerRecord;
import dev.lumenmc.inventory.tracker.logic.TrackerData;
import dev.lumenmc.inventory.tracker.logic.WorldKey;
import dev.lumenmc.inventory.tracker.panel.HttpWarehouseSource;
import dev.lumenmc.inventory.tracker.panel.WarehouseSource;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.world.level.storage.LevelResource;

/** The remembered containers of the current world or server, plus the optional panel copy. */
public final class Tracker {
    private static final long PANEL_TTL_MS = 60_000L;

    private static TrackerData data = new TrackerData();
    private static Path file;

    private static volatile List<ContainerRecord> panel = List.of();
    private static volatile long panelAt;
    private static volatile boolean panelBusy;
    private static volatile String panelError = "";
    /** Bumped when the panel settings change or the world is left, so an answer already on its way is dropped. */
    private static volatile int panelGen;

    private Tracker() {}

    // ---- local data ------------------------------------------------------------------------------------------

    static void join(Minecraft mc) {
        String key = worldKey(mc);
        file = dev.lumenmc.inventory.core.ConfigFiles.dir().resolve("chesttracker").resolve(key + ".json");
        backup(file);
        data = TrackerData.load(file);
        LumenInventory.LOGGER.info("Loaded {} remembered containers from {}", data.size(), file);
    }

    /** A copy of the file as it was when the world was joined, so a bad session can never destroy what was remembered before it. */
    private static void backup(Path f) {
        try {
            if (java.nio.file.Files.exists(f) && java.nio.file.Files.size(f) > 40) {
                java.nio.file.Files.copy(f, f.resolveSibling(f.getFileName() + ".bak"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            LumenInventory.LOGGER.warn("Could not back up {}", f, e);
        }
    }

    static void leave() {
        data = new TrackerData();
        file = null;
        panelChanged();
    }

    private static String worldKey(Minecraft mc) {
        ServerData sd = mc.getCurrentServer();
        if (sd != null) return WorldKey.server(sd.ip);
        if (mc.getSingleplayerServer() != null) {
            Path root = mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
            return WorldKey.world(String.valueOf(root.getFileName()));
        }
        return "unknown";
    }

    public static TrackerData data() { return data; }

    static void record(ContainerRecord r) {
        data.record(r);
        save();
    }

    public static void forget(ContainerRecord r) {
        if (data.remove(r)) save();
    }

    static void save() {
        if (file == null) return;
        try {
            data.save(file);
        } catch (IOException e) {
            LumenInventory.LOGGER.error("Could not write {}", file, e);
        }
    }

    /** Local records, plus the panel's when that source is on. */
    public static List<ContainerRecord> all() {
        List<ContainerRecord> out = new ArrayList<>(data.all());
        if (ClientConfig.get().panelEnabled) out.addAll(panel);
        return out;
    }

    // ---- panel -----------------------------------------------------------------------------------------------

    /** Call after the panel settings changed: forget the cached copy. */
    public static void panelChanged() {
        panelGen++;
        panel = List.of();
        panelAt = 0;
        panelError = "";
    }

    public static String panelError() { return panelError; }

    /** Loads the panel warehouse when it is on and older than a minute; runs {@code done} on the game thread when new data arrived. */
    public static void refreshPanel(Runnable done) {
        ClientConfig c = ClientConfig.get();
        if (!c.panelEnabled || panelBusy || System.currentTimeMillis() - panelAt < PANEL_TTL_MS) return;
        HttpWarehouseSource src = new HttpWarehouseSource(c.panelUrl, c.panelToken);
        Minecraft mc = Minecraft.getInstance();
        if (!src.usable()) {
            panelError = "url/token";
            mc.execute(done);
            return;
        }
        panelBusy = true;
        int gen = panelGen;
        WarehouseSource use = src;
        use.fetch().whenComplete((list, err) -> {
            panelBusy = false;
            if (gen != panelGen) return;
            panelAt = System.currentTimeMillis();
            if (err != null) {
                Throwable root = err.getCause() != null ? err.getCause() : err;
                panelError = String.valueOf(root.getMessage());
            } else {
                panelError = "";
                panel = list;
            }
            mc.execute(done);
        });
    }
}
