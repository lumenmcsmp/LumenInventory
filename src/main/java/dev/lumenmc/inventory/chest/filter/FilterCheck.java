package dev.lumenmc.inventory.chest.filter;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * Checks what the user typed in the include/exclude boxes, so the panel can point at a bad entry before running.
 * Pure (the registry lookup is passed in), so it is unit-tested. Mirrors how {@link ItemMatcher} reads the text.
 */
public final class FilterCheck {
    public static final int MAX_ENTRIES = 64;
    private static final Pattern SYNTAX = Pattern.compile("^#?(?:[a-z0-9_.-]+:)?[a-z0-9_./-]+$");

    /** {@code reason} is a translation key suffix: "syntax", "unknown" or "too_many". */
    public record Problem(String entry, String reason) {
        /**
         * Whether the panel must refuse to start with this entry. A typo in a vanilla id (or bad syntax) would silently change what
         * moves, so those block. An id of another namespace the game does not know is usually a mod that is not installed here
         * (a saved filter, a shared config): the server ignores it, the panel only warns.
         */
        public boolean blocking() {
            if (!reason.equals("unknown")) return true;
            String id = entry.contains(":") ? entry : "minecraft:" + entry;
            return id.startsWith("minecraft:");
        }
    }

    /** True if any of these problems must stop a run. */
    public static boolean anyBlocking(List<Problem> problems) {
        for (Problem p : problems) if (p.blocking()) return true;
        return false;
    }

    private FilterCheck() {
    }

    /** All problems found, in order; empty when the text is fine (or blank). Tags are only checked for syntax. */
    public static List<Problem> check(String text, Predicate<String> itemExists) {
        List<Problem> problems = new ArrayList<>();
        if (text == null || text.isBlank()) return problems;
        int n = 0;
        for (String raw : text.split("[,;\\s]+")) {
            String entry = raw.trim();
            if (entry.isEmpty()) continue;
            if (++n > MAX_ENTRIES) {
                problems.add(new Problem(entry, "too_many"));
                break;
            }
            if (!SYNTAX.matcher(entry).matches()) {
                problems.add(new Problem(entry, "syntax"));
            } else if (!entry.startsWith("#")) {
                String id = entry.contains(":") ? entry : "minecraft:" + entry;
                if (!itemExists.test(id)) problems.add(new Problem(entry, "unknown"));
            }
        }
        return problems;
    }
}
