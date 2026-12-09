package dev.lumenmc.inventory.tracker;

import static org.junit.jupiter.api.Assertions.*;

import dev.lumenmc.inventory.tracker.logic.*;
import dev.lumenmc.inventory.tracker.logic.Finder.Hit;
import dev.lumenmc.inventory.tracker.panel.HttpWarehouseSource;
import dev.lumenmc.inventory.tracker.panel.PanelParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LogicTest {
    private static ContainerRecord rec(String dim, int x, int y, int z, Map<String, Integer> items, long t) {
        return new ContainerRecord(dim, x, y, z, "chest", new LinkedHashMap<>(items), t);
    }

    @Test
    void aggregateSumsSortsAndSkipsEmpty() {
        var m = Aggregator.aggregate(Arrays.asList(new Aggregator.Stack("minecraft:dirt", 10), new Aggregator.Stack("minecraft:gold_ingot", 64),
                new Aggregator.Stack("minecraft:dirt", 60), new Aggregator.Stack("minecraft:air", 1), new Aggregator.Stack("minecraft:x", 0), null));
        assertEquals(List.of("minecraft:dirt", "minecraft:gold_ingot"), new ArrayList<>(m.keySet()));
        assertEquals(70, m.get("minecraft:dirt"));
    }

    @Test
    void recordReplacesSameSpotAndDoubleChestAbsorbsSingles() {
        TrackerData d = new TrackerData();
        d.record(rec("minecraft:overworld", 1, 64, 1, Map.of("minecraft:dirt", 1), 1));
        d.record(rec("minecraft:overworld", 1, 64, 1, Map.of("minecraft:dirt", 5), 2));
        assertEquals(1, d.size());
        d.record(rec("minecraft:overworld", 0, 64, 1, Map.of("minecraft:stone", 3), 3).withSecond(1, 64, 1));
        assertEquals(1, d.size());
        assertTrue(d.all().get(0).covers("minecraft:overworld", 1, 64, 1));
        assertFalse(d.all().get(0).covers("minecraft:the_nether", 1, 64, 1));
        assertTrue(d.removeAt("minecraft:overworld", 1, 64, 1));
        assertEquals(0, d.size());
    }

    @Test
    void persistenceRoundTripAndBrokenFile(@TempDir Path dir) throws IOException {
        Path f = dir.resolve("sub/w.json");
        TrackerData d = new TrackerData();
        d.record(rec("minecraft:the_nether", 5, 70, -3, Map.of("minecraft:quartz", 12), 99).withSecond(6, 70, -3));
        d.save(f);
        TrackerData back = TrackerData.load(f);
        ContainerRecord r = back.all().get(0);
        assertEquals(12, r.items.get("minecraft:quartz"));
        assertTrue(r.dbl);
        assertEquals(99, r.time);
        Files.writeString(f, "{not json");
        assertEquals(0, TrackerData.load(f).size());
        assertTrue(Files.exists(dir.resolve("sub/w.json.broken")));
        assertEquals(0, TrackerData.load(dir.resolve("none.json")).size());
    }

    @Test
    void panelRecordsAreNotPersisted(@TempDir Path dir) throws IOException {
        ContainerRecord r = rec("minecraft:overworld", 0, 0, 0, Map.of("minecraft:dirt", 1), 1);
        r.panel = true;
        TrackerData d = new TrackerData();
        d.record(r);
        d.save(dir.resolve("a.json"));
        assertFalse(TrackerData.load(dir.resolve("a.json")).all().get(0).panel);
    }

    @Test
    void finderFlattenSearchFilterSort() {
        var near = rec("minecraft:overworld", 10, 64, 0, Map.of("minecraft:diamond", 5, "minecraft:dirt", 200), 10);
        var far = rec("minecraft:overworld", 300, 64, 0, Map.of("minecraft:diamond", 50), 20);
        var nether = rec("minecraft:the_nether", 0, 64, 0, Map.of("minecraft:diamond", 1), 30);
        List<Hit> hits = Finder.flatten(List.of(near, far, nether), id -> id.substring(id.indexOf(':') + 1).replace('_', ' '));
        assertEquals(4, hits.size());
        assertTrue(Finder.matches("dia", hits.stream().filter(h -> h.itemId().equals("minecraft:diamond")).findFirst().orElseThrow().searchText())); // Map.of has no fixed order
        assertTrue(Finder.matches("gold ingot", "Gold Ingot minecraft:gold_ingot"));
        assertFalse(Finder.matches("emerald", hits.get(0).searchText()));
        List<Hit> diamonds = new ArrayList<>(hits.stream().filter(h -> h.itemId().equals("minecraft:diamond")).toList());
        diamonds.sort(Finder.nearest("minecraft:overworld", 0, 64, 0));
        assertEquals(10, diamonds.get(0).rec().x);
        assertEquals("minecraft:the_nether", diamonds.get(2).rec().dim); // other dimension last
        assertEquals(1, diamonds.stream().filter(Finder.within(100, "minecraft:overworld", 0, 64, 0)).count());
        assertEquals(1, diamonds.stream().filter(Finder.inDimension("minecraft:the_nether")).count());
        diamonds.sort(Finder.mostItems());
        assertEquals(50, diamonds.get(0).count());
        diamonds.sort(Finder.newest());
        assertEquals(30, diamonds.get(0).rec().time);
    }

    @Test
    void ageUnits() {
        assertEquals(Finder.Unit.NOW, Finder.age(5_000).unit());
        assertEquals(new Finder.Age(Finder.Unit.MINUTES, 2), Finder.age(125_000));
        assertEquals(new Finder.Age(Finder.Unit.HOURS, 3), Finder.age(3 * 3600_000L + 5));
        assertEquals(new Finder.Age(Finder.Unit.DAYS, 2), Finder.age(2 * 86400_000L));
    }

    @Test
    void worldKeys() {
        assertEquals("server-play.example.com_25565", WorldKey.server("Play.Example.com:25565"));
        assertEquals("world-my_world", WorldKey.world("My World"));
        assertEquals("unknown", WorldKey.sanitize("../"));
        assertFalse(WorldKey.sanitize("a/../b").contains("/"));
    }

    @Test
    void panelParserGroupsLocationsPerContainer() {
        String body = """
            {"items":[
             {"itemId":"minecraft:diamond","total":9,"warehouse":{"total":9,"locations":[
               {"dimension":"overworld","position":{"x":1,"y":2,"z":3},"zoneId":"a","count":5},
               {"dimension":"minecraft:overworld","position":{"x":9,"y":2,"z":3},"zoneId":"a","count":4}]},
              "farms":{"total":0,"locations":[{"dimension":"","count":3}]}},
             {"itemId":"minecraft:dirt","total":7,"warehouse":{"locations":[
               {"dimension":"overworld","position":{"x":1,"y":2,"z":3},"zoneId":"a","count":7}]}}]}""";
        List<ContainerRecord> out = PanelParser.parse(body, 5);
        assertEquals(2, out.size());
        ContainerRecord a = out.get(0);
        assertTrue(a.panel);
        assertEquals("minecraft:overworld", a.dim);
        assertEquals(List.of("minecraft:dirt", "minecraft:diamond"), new ArrayList<>(a.items.keySet())); // 7 before 5
        assertEquals("a", a.label);
        assertTrue(PanelParser.parse("{}", 0).isEmpty());
    }

    @Test
    void panelUrlAndUsable() {
        assertEquals("https://p.example.com", HttpWarehouseSource.normalizeUrl(" https://p.example.com// "));
        assertEquals("", HttpWarehouseSource.normalizeUrl("ftp://x"));
        assertFalse(new HttpWarehouseSource("https://x", "").usable());
        assertTrue(new HttpWarehouseSource("https://x", "slc_abc").usable());
    }

    @Test
    void panelUrlRejectsCleartextToRemoteHostsAndBadAddresses() {
        assertEquals("http://192.168.0.35:8080", HttpWarehouseSource.normalizeUrl("http://192.168.0.35:8080/"));
        assertEquals("http://localhost:8080", HttpWarehouseSource.normalizeUrl("http://localhost:8080"));
        assertEquals("http://127.0.0.1:8080", HttpWarehouseSource.normalizeUrl("http://127.0.0.1:8080"));
        assertEquals("", HttpWarehouseSource.normalizeUrl("http://panel.example.com"));
        assertEquals("", HttpWarehouseSource.normalizeUrl("http://8.8.8.8"));
        assertEquals("", HttpWarehouseSource.normalizeUrl("http://172.32.0.1"));
        assertEquals("", HttpWarehouseSource.normalizeUrl("https://user:pw@p.example.com"));
        assertEquals("", HttpWarehouseSource.normalizeUrl("https://bad host"));
        assertEquals("", HttpWarehouseSource.normalizeUrl("https://"));
        // a bad address must fail the future, never throw out of fetch()
        assertTrue(new HttpWarehouseSource("https://bad host", "slc_x").fetch().isCompletedExceptionally());
    }

    @Test
    void loadRepairsNullsAndSetsAsideHugeFiles(@TempDir Path dir) throws IOException {
        Path f = dir.resolve("w.json");
        Files.writeString(f, "{\"version\":1,\"containers\":[{\"dim\":\"minecraft:overworld\",\"x\":1,\"y\":2,\"z\":3,\"kind\":null,"
                + "\"items\":{\"minecraft:dirt\":null,\"minecraft:stone\":-4,\"minecraft:gold_ingot\":7},\"label\":null}]}");
        TrackerData d = TrackerData.load(f);
        ContainerRecord r = d.all().get(0);
        assertEquals(Map.of("minecraft:gold_ingot", 7), r.items);
        assertEquals("chest", r.kind);
        assertEquals(7, r.total());
        assertEquals(1, Finder.flatten(d.all(), id -> id).size());

        Path big = dir.resolve("big.json");
        try (var ch = java.nio.channels.FileChannel.open(big, java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.WRITE)) {
            ch.position(TrackerData.MAX_FILE_BYTES + 1);
            ch.write(java.nio.ByteBuffer.wrap(new byte[] {' '}));
        }
        assertEquals(0, TrackerData.load(big).size());
        assertTrue(Files.exists(dir.resolve("big.json.broken")));
    }
}
