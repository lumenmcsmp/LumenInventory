package dev.lumenmc.inventory.stash.client;

import java.util.function.ToIntFunction;

/** Geometry of an assigned chest's name above the window (unit tested). */
public final class AssignLabel {
    /** Width of the "Find" button at the top right, which the name must not reach. */
    public static final int FIND_BUTTON = 44;

    private AssignLabel() {}

    public static int room(int windowLeft, int windowWidth, int textX) {
        return Math.max(0, windowLeft + windowWidth - FIND_BUTTON - 4 - textX);
    }

    /** The name, cut with "..." when it is wider than {@code max}. */
    public static String fit(String name, int max, ToIntFunction<String> width) {
        if (width.applyAsInt(name) <= max) return name;
        int end = name.length();
        while (end > 0 && width.applyAsInt(name.substring(0, end) + "...") > max) end--;
        if (end > 0 && Character.isHighSurrogate(name.charAt(end - 1))) end--;
        return name.substring(0, end) + "...";
    }
}
