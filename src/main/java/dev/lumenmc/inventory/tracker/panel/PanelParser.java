package dev.lumenmc.inventory.tracker.panel;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.lumenmc.inventory.tracker.logic.Aggregator;
import dev.lumenmc.inventory.tracker.logic.ContainerRecord;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads the answer of {@code GET /api/warehouse} of a LumenMC panel:
 * {@code {"items":[{"itemId":"minecraft:diamond","total":9,"warehouse":{"total":5,"locations":[{"dimension":"minecraft:overworld",
 * "position":{"x":1,"y":2,"z":3},"zoneId":"a","count":5}]},"farms":{...same...}}]}}.
 * Locations are grouped back into one record per container. Locations without a position are skipped.
 */
public final class PanelParser {
    private PanelParser() {}

    public static List<ContainerRecord> parse(String body, long now) {
        Map<String, ContainerRecord> byKey = new LinkedHashMap<>();
        JsonObject root = JsonParser.parseString(body).getAsJsonObject();
        if (!root.has("items") || !root.get("items").isJsonArray()) return List.of();
        for (JsonElement e : root.getAsJsonArray("items")) {
            if (!e.isJsonObject()) continue;
            JsonObject it = e.getAsJsonObject();
            String id = str(it, "itemId");
            if (id.isEmpty()) continue;
            for (String group : new String[] {"warehouse", "farms"}) {
                if (!it.has(group) || !it.get(group).isJsonObject()) continue;
                JsonObject g = it.getAsJsonObject(group);
                if (!g.has("locations") || !g.get("locations").isJsonArray()) continue;
                for (JsonElement le : g.getAsJsonArray("locations")) {
                    if (!le.isJsonObject()) continue;
                    JsonObject l = le.getAsJsonObject();
                    if (!l.has("position") || !l.get("position").isJsonObject()) continue;
                    JsonObject p = l.getAsJsonObject("position");
                    int count = (int) num(l, "count");
                    if (count <= 0) continue;
                    String dim = normalizeDim(str(l, "dimension"));
                    ContainerRecord r = new ContainerRecord(dim, (int) num(p, "x"), (int) num(p, "y"), (int) num(p, "z"), "panel",
                            new LinkedHashMap<>(), now);
                    r.panel = true;
                    r.label = str(l, "zoneId");
                    ContainerRecord have = byKey.putIfAbsent(r.key(), r);
                    (have == null ? r : have).items.merge(id, count, Integer::sum);
                }
            }
        }
        List<ContainerRecord> out = new ArrayList<>(byKey.values());
        for (ContainerRecord r : out) {
            List<Aggregator.Stack> stacks = new ArrayList<>();
            r.items.forEach((k, v) -> stacks.add(new Aggregator.Stack(k, v)));
            r.items = Aggregator.aggregate(stacks);
        }
        return out;
    }

    /** The panel may report "overworld" or "minecraft:overworld"; the game always says the second. */
    public static String normalizeDim(String d) {
        if (d == null || d.isBlank()) return "minecraft:overworld";
        return d.contains(":") ? d : "minecraft:" + d;
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : "";
    }

    private static long num(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? (long) o.get(k).getAsDouble() : 0;
    }
}
