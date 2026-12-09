package dev.lumenmc.inventory.tidyup.client;

/** Pure geometry for the button grid shown next to an open container (no Minecraft state, unit tested). */
public final class ButtonLayout {
    public static final int WIDTH = 20, HEIGHT = 14, GAP = 2, COLS = 3;

    private ButtonLayout() {}

    /**
     * Top-left corner of the button at (row, col). The grid hugs the container window's top-left corner from the
     * outside: it sits left of the window, its right edge {@code GAP} px from the window edge and its first row
     * flush with the window's top edge. Columns grow leftwards, rows downwards.
     */
    public static int[] cell(int windowLeft, int windowTop, int row, int col) {
        int x = windowLeft - GAP - (COLS - col) * (WIDTH + GAP) + GAP;
        int y = windowTop + row * (HEIGHT + GAP);
        return new int[]{x, y};
    }
}
