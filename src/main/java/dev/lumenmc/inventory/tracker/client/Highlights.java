package dev.lumenmc.inventory.tracker.client;

import dev.lumenmc.inventory.tracker.logic.ContainerRecord;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;

/** Containers outlined through walls for a while. Drawn from the level render event. */
public final class Highlights {
    private static final int COLOR = 0xFFFFD25A;
    private static final int PANEL_COLOR = 0xFF4DD0FF;
    private static final int MAX = 60;

    /** Slow blink: outline on for this long, then off for the rest of the period. */
    static final long BLINK_ON_MS = 800, BLINK_PERIOD_MS = 1300;

    static boolean lit(long now) {
        return Math.floorMod(now, BLINK_PERIOD_MS) < BLINK_ON_MS;
    }

    private record Target(ContainerRecord rec, String label, long until) {}

    private static final List<Target> TARGETS = new ArrayList<>();

    private Highlights() {}

    public static synchronized void add(ContainerRecord rec, String label) {
        TARGETS.removeIf(t -> t.rec.key().equals(rec.key()));
        if (TARGETS.size() >= MAX) TARGETS.remove(0);
        TARGETS.add(new Target(rec, label, System.currentTimeMillis() + Math.max(1, Math.min(ClientConfig.get().highlightSeconds, 3600)) * 1000L));
    }

    private static boolean gone(Minecraft mc, ContainerRecord r) {
        BlockPos p = new BlockPos(r.x, r.y, r.z);
        return mc.level.hasChunkAt(p) && Capture.kindOf(mc.level.getBlockState(p)) == null;
    }

    public static synchronized void clear() { TARGETS.clear(); }

    public static synchronized boolean any() { return !TARGETS.isEmpty(); }

    public static synchronized void draw() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || TARGETS.isEmpty()) return;
        long now = System.currentTimeMillis();
        String dim = mc.level.dimension().identifier().toString();
        // a container that was broken or replaced while it was outlined: drop it (only when its chunk is loaded; panel spots may be any block)
        TARGETS.removeIf(t -> t.until < now || !t.rec.panel && t.rec.dim.equals(dim) && gone(mc, t.rec));
        for (Target t : TARGETS) {
            ContainerRecord r = t.rec;
            if (!r.dim.equals(dim)) continue;
            int color = r.panel ? PANEL_COLOR : COLOR;
            BlockPos a = new BlockPos(r.x, r.y, r.z);
            if (lit(now)) {
                Gizmos.cuboid(a, GizmoStyle.stroke(color, 3f)).setAlwaysOnTop();
                if (r.dbl) Gizmos.cuboid(new BlockPos(r.x2, r.y2, r.z2), GizmoStyle.stroke(color, 3f)).setAlwaysOnTop();
            }
            Gizmos.billboardTextOverBlock(t.label, a, 0, color, 0.6f).setAlwaysOnTop();
        }
    }
}
