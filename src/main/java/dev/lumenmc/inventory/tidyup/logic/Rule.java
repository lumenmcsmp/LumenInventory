package dev.lumenmc.inventory.tidyup.logic;

/** One custom-sort rule as text: "item:minecraft:stone", "tag:minecraft:logs" or "mod:create". Pure, no Minecraft imports. */
public record Rule(Kind kind, String value) {
    public enum Kind { ITEM, TAG, MOD }

    /** Parses a rule string; returns null when it is malformed. */
    public static Rule parse(String text) {
        if (text == null) return null;
        int colon = text.indexOf(':');
        if (colon <= 0 || colon == text.length() - 1) return null;
        String head = text.substring(0, colon).trim().toLowerCase();
        String value = text.substring(colon + 1).trim();
        if (value.startsWith("#")) value = value.substring(1);
        if (value.isEmpty()) return null;
        return switch (head) {
            case "item" -> new Rule(Kind.ITEM, value);
            case "tag" -> new Rule(Kind.TAG, value);
            case "mod" -> new Rule(Kind.MOD, value.toLowerCase());
            default -> null;
        };
    }

    public String text() { return kind.name().toLowerCase() + ":" + value; }
}
