package dev.lumenmc.inventory.stash.client;

import dev.lumenmc.inventory.stash.net.StashInfo;
import dev.lumenmc.inventory.stash.net.StashResult;
import net.minecraft.network.chat.Component;

/** What the client last heard from the server: its limits (on join) and the outcome of the last request. */
public final class ClientState {
    private static volatile StashInfo info;
    private static volatile Component lastResult = Component.empty();

    private static volatile int unloadable;

    private ClientState() {
    }

    /** Id of the last window the server said the unload button belongs on (0 = none). */
    public static int unloadable() {
        return unloadable;
    }

    public static void setUnloadable(int containerId) {
        unloadable = containerId;
    }

    /** Null until the server sent its limits, i.e. the mod is not installed there. */
    public static StashInfo info() {
        return info;
    }

    public static void setInfo(StashInfo value) {
        info = value;
    }

    public static Component lastResult() {
        return lastResult;
    }

    public static void setResult(StashResult r) {
        lastResult = Component.translatable(r.messageKey(), r.messageArgs());
    }

    /** Forgets everything when leaving a world, so a stale server's numbers never show on the next one. */
    public static void reset() {
        info = null;
        unloadable = 0;
        lastResult = Component.empty();
    }
}
