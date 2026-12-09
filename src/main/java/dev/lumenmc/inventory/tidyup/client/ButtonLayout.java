package dev.lumenmc.inventory.tidyup.client;

/** Pure geometry for the button grid shown next to an open container (no Minecraft state, unit tested). */
public final class ButtonLayout {
    public static final int WIDTH = 20, HEIGHT = 14, GAP = 2, COLS = 3;

    /** Extra space between two groups of buttons, and the further space before "inventory to shulkers". */
    public static final int GROUP_GAP = 4, EXTRA_GAP = 8;
    /** Groups with a container open: sort and settings, to the inventory, to the container, to shulkers. */
    public static final int GROUPS = 4;

    private ButtonLayout() {}

    private static int before(int group) {
        return group == GROUPS - 1 ? GROUP_GAP + EXTRA_GAP : GROUP_GAP;
    }

    /**
     * Where each button of a strip starts, along the strip's axis. {@code sizes[g]} buttons in group g, {@code step} =
     * button size + gap. Empty groups take no room. The last element of the result is the length of the whole strip.
     */
    public static int[] strip(int[] sizes, int step) {
        int n = 0;
        for (int s : sizes) n += s;
        int[] out = new int[n + 1];
        int at = 0, i = 0;
        for (int g = 0; g < sizes.length; g++) {
            if (sizes[g] == 0) continue;
            if (i > 0) at += before(g);
            for (int k = 0; k < sizes[g]; k++, at += step) out[i++] = at;
        }
        out[n] = Math.max(0, at - GAP);
        return out;
    }

    /**
     * Top-left corner of the button at (row, col). The grid hugs the container window's top-left corner from the
     * outside: it sits left of the window, its right edge {@code GAP} px from the window edge and its first row
     * flush with the window's top edge. Columns grow leftwards, rows downwards.
     */
    public static int[] cell(int windowLeft, int windowTop, int row, int col) {
        int x = windowLeft - GAP - (COLS - col) * (WIDTH + GAP) + GAP;
        int y = windowTop + row * (HEIGHT + GAP);
        for (int g = 1; g <= row; g++) y += before(g);
        return new int[]{x, y};
    }
}
