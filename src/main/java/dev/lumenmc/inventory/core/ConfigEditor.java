package dev.lumenmc.inventory.core;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Reads and writes simple fields of a config object by name, for the in-game "set" commands. Supports int,
 * boolean, String, enum and List&lt;String&gt; fields (lists are written comma separated). No Minecraft types, so it
 * is unit-tested. The caller clamps and saves afterwards.
 */
public final class ConfigEditor {
    /** {@code key} is a message of {@code lumeninventory.cmd.*}; on success it is "saved" with "name = value". */
    public record Result(boolean ok, String key, Object... args) {
    }

    private ConfigEditor() {
    }

    /** Names of the fields that can be edited, in declaration order. */
    public static List<String> options(Class<?> type) {
        List<String> names = new ArrayList<>();
        for (Field f : type.getDeclaredFields()) if (editable(f)) names.add(f.getName());
        return names;
    }

    private static boolean editable(Field f) {
        int m = f.getModifiers();
        if (!Modifier.isPublic(m) || Modifier.isStatic(m) || Modifier.isFinal(m)) return false;
        Class<?> t = f.getType();
        if (t == int.class || t == boolean.class || t == String.class || t.isEnum()) return true;
        return t == List.class && f.getGenericType() instanceof ParameterizedType p && p.getActualTypeArguments()[0] == String.class;
    }

    private static Field find(Object cfg, String name) {
        for (Field f : cfg.getClass().getDeclaredFields()) if (f.getName().equals(name) && editable(f)) return f;
        return null;
    }

    /** Current value as text, or null when there is no such option. */
    public static String get(Object cfg, String name) {
        Field f = find(cfg, name);
        if (f == null) return null;
        try {
            Object v = f.get(cfg);
            if (v instanceof List<?> list) return list.isEmpty() ? "[]" : list.stream().map(String::valueOf).collect(Collectors.joining(", "));
            return String.valueOf(v);
        } catch (IllegalAccessException e) {
            return null;
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Result set(Object cfg, String name, String raw) {
        Field f = find(cfg, name);
        if (f == null) return new Result(false, "unknown_option_list", name, String.join(", ", options(cfg.getClass())));
        String value = raw == null ? "" : raw.trim();
        try {
            Class<?> t = f.getType();
            if (t == int.class) {
                try {
                    f.setInt(cfg, Integer.parseInt(value));
                } catch (NumberFormatException e) {
                    return new Result(false, "not_number", value);
                }
            } else if (t == boolean.class) {
                if (!value.equalsIgnoreCase("true") && !value.equalsIgnoreCase("false")) return new Result(false, "not_boolean", value);
                f.setBoolean(cfg, Boolean.parseBoolean(value));
            } else if (t == String.class) {
                f.set(cfg, value);
            } else if (t.isEnum()) {
                for (Object c : t.getEnumConstants()) {
                    if (((Enum) c).name().equalsIgnoreCase(value)) {
                        f.set(cfg, c);
                        return new Result(true, "saved", name + " = " + c);
                    }
                }
                return new Result(false, "not_one_of", value, Arrays.stream(t.getEnumConstants()).map(c -> ((Enum<?>) c).name().toLowerCase(Locale.ROOT)).collect(Collectors.joining(", ")));
            } else {
                List<String> list = new ArrayList<>();
                if (!value.isEmpty() && !value.equalsIgnoreCase("none")) {
                    for (String part : value.split(",")) if (!part.isBlank()) list.add(part.trim());
                }
                f.set(cfg, list);
            }
            return new Result(true, "saved", name + " = " + get(cfg, name));
        } catch (IllegalAccessException e) {
            return new Result(false, "cannot_set", name);
        }
    }
}
