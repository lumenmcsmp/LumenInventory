package dev.lumenmc.inventory.core;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * One-time COPY of the configs of the mods this one replaces into config/lumeninventory/. For each file the newest
 * generation wins (the {@code lumen*} name, then the original one); a file that already exists is never touched and the old
 * files are never changed or deleted. A broken old file is copied as it is, so the usual "never overwrite it" rules apply.
 */
public final class LegacyMigration {
    private LegacyMigration() {}

    /** target (inside config/lumeninventory/), then the old paths (inside config/) from newest to oldest. */
    static final String[][] FILES = {
            {"tidyup-client.json", "lumentidyup-client.json", "tidyup-client.json"},
            {"tidyup-server.json", "lumentidyup-server.json", "tidyup-server.json"},
            {"tidyup-locks.json", "lumentidyup-locks.json", "tidyup-locks.json"},
            {"stashrange.json", "lumenstashrange.json", "stashrange.json"},
            {"stashrange-client.json", "lumenstashrange-client.json", "stashrange-client.json"},
            {"autoshulker-server.json", "lumenautoshulker-server.json", "autoshulker-server.json"},
            {"autoshulker-client.json", "lumenautoshulker-client.json", "autoshulker-client.json"},
            {"chesttoshulker.json", "lumenchesttoshulker/config.json", "chesttoshulker/config.json"},
            {"chesttoshulker-client.json", "lumenchesttoshulker/client.json", "chesttoshulker/client.json"},
            {"oneclick.json", "lumenoneclickcrafting.json", "oneclickcrafting.json"},
            {"chesttracker.json", "lumenchesttracker.json"},
    };

    /** Returns the targets that were created. */
    public static List<String> run(Path configRoot) {
        List<String> done = new ArrayList<>();
        Path dir = configRoot.resolve("lumeninventory");
        try {
            for (String[] row : FILES) {
                Path target = dir.resolve(row[0]);
                if (Files.exists(target)) continue;
                for (int i = 1; i < row.length; i++) {
                    Path old = configRoot.resolve(row[i]);
                    if (!Files.isRegularFile(old)) continue;
                    Files.createDirectories(dir);
                    Files.copy(old, target);
                    done.add(row[0]);
                    break;
                }
            }
            copyTrackerData(configRoot, dir, done);
            seedLocks(configRoot, dir, done);
        } catch (IOException e) {
            org.slf4j.LoggerFactory.getLogger("lumeninventory").error("Could not copy the old configs; the old files are untouched", e);
        }
        return done;
    }

    /**
     * The chests LumenChestTracker remembered, one file per world or server. Copied only while the new folder does not exist,
     * so deleting a file there to start over does not bring the old one back.
     */
    private static void copyTrackerData(Path configRoot, Path dir, List<String> done) throws IOException {
        Path old = configRoot.resolve("lumenchesttracker");
        Path to = dir.resolve("chesttracker");
        if (!Files.isDirectory(old) || Files.exists(to)) return;
        Files.createDirectories(to);
        try (var files = Files.newDirectoryStream(old, "*.json")) {
            for (Path file : files) {
                if (!Files.isRegularFile(file)) continue;
                Files.copy(file, to.resolve(file.getFileName()));
                done.add("chesttracker/" + file.getFileName());
            }
        }
    }

    /**
     * StashRange without TidyUp kept its own slot locks (one set for every world). There is a single lock store now, so those
     * become the default set ("*") of every world, but only when TidyUp had never been installed here.
     */
    private static void seedLocks(Path configRoot, Path dir, List<String> done) throws IOException {
        Path locks = dir.resolve("tidyup-locks.json");
        Path stash = dir.resolve("stashrange-client.json");
        if (!done.contains("stashrange-client.json") || Files.exists(locks) || Files.exists(dir.resolve("tidyup-client.json"))) return;
        try {
            JsonObject o = new Gson().fromJson(Files.readString(stash), JsonObject.class);
            if (o == null || !o.has("lockedSlots")) return;
            JsonArray slots = o.getAsJsonArray("lockedSlots");
            if (slots.isEmpty()) return;
            JsonObject out = new JsonObject();
            out.add("*", slots);
            Files.writeString(locks, new Gson().toJson(out));
            done.add("tidyup-locks.json");
        } catch (RuntimeException e) {
            // an unreadable old file simply seeds nothing
        }
    }
}
