package dev.lumenmc.inventory.tidyup.client;

/** Pure maths for the lock mark (a padlock icon in the slot's top-right corner) so it can be unit tested. */
public final class LockMark {
    public static final int DEFAULT_RADIUS = 3, MAX_RADIUS = 8;

    /** Padlock pixel art: 'O' = dark outline, 'X' = body (in the configured colour), '.' = nothing. */
    public static final String[] ICON = {
            "..OOO..",
            ".OXXXO.",
            ".OX.XO.",
            ".OX.XO.",
            "OOOOOOO",
            "OXXXXXO",
            "OXXOXXO",
            "OXXXXXO",
            "OOOOOOO",
    };
    public static final int ICON_W = ICON[0].length(), ICON_H = ICON.length, MAX_SCALE = 2;

    private LockMark() {}

    /** Whole pixels per icon pixel for a configured size (1..MAX_RADIUS): 1 up to 4, 2 from 5 on. */
    public static int scale(int radius) {
        return Math.max(1, Math.min(MAX_SCALE, Math.round(clampRadius(radius) / 3f)));
    }

    public static int clampRadius(int r) {
        return Math.max(1, Math.min(MAX_RADIUS, r));
    }

    /** "#RRGGBB" / "RRGGBB" to 0xRRGGBB; null when it is not a colour. */
    public static Integer parseColor(String s) {
        if (s == null) return null;
        String t = s.trim();
        if (t.startsWith("#")) t = t.substring(1);
        if (t.length() != 6) return null;
        try {
            return Integer.parseInt(t, 16);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** ARGB from a colour and an opacity in percent (clamped to 0-100). */
    public static int argb(String color, int opacityPercent) {
        Integer rgb = parseColor(color);
        if (rgb == null) rgb = 0xD03030;
        int a = Math.round(Math.max(0, Math.min(100, opacityPercent)) * 255 / 100f);
        return (a << 24) | rgb;
    }
}
