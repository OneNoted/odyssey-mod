package odyssey;

import static org.junit.jupiter.api.Assertions.*;

import com.sun.management.ThreadMXBean;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import odyssey.lookup.Catalogue;
import odyssey.lookup.Catalogue.*;
import odyssey.lookup.Library;
import odyssey.lookup.Relations;
import odyssey.lookup.Results;
import odyssey.lookup.Search;
import odyssey.preview.Invented;
import org.junit.jupiter.api.Test;

class LookupTest {
    private static byte[] json(String s) { return s.getBytes(StandardCharsets.UTF_8); }

    private static final byte[] ITEMS = json("""
        [
          {"displayName":"Lantern","type":"weapon","subType":"bow","tier":"mythic",
           "requirements":{"level":102,"strength":18},"sets":["Embers"],
           "icon":{"format":"attribute","value":{"id":"example:rod","customModelData":{"rangeDispatch":[44],"select":["test"]}}},
           "base":{"baseDamage":{"min":1,"max":10}},"identifications":{"rawStrength":4,
           "walkSpeed":{"min":6,"max":16},"raw1stSpellCost":{"min":-2,"max":-7},"mainAttackDamage":21},
           "dropMeta":{"type":["event","merchant"],"name":"Flint Park","coordinates":[10,20,30,40]},
           "majorIds":{"Spark":"<span>Fire &amp; light</span>"},"lore":"<span>Glow\\ue120\\udb80\\udc00</span>"},
          {"displayName":"Lanternfish","type":"weapon","subType":"bow","tier":"normal","requirements":{"level":99},
           "icon":{"format":"attribute","value":{"id":"example:fin","customModelData":3}}},
          {"displayName":"Snow Lantern","type":"armour","subType":"boots","tier":"rare","requirements":{"level":84},
           "icon":{"format":"skin","value":"hash"},"sets":["Embers"]},
          {"displayName":"Plantern","type":"weapon","subType":"bow","tier":"legendary","requirements":{"level":101}},
          {"displayName":"Glow fin","type":"ingredient","tier":"TIER_3","requirements":{"level":9,"skills":["cooking"]},
           "droppedBy":[{"name":"Bobby","coords":null},{"name":"Lark","coords":[[1,2,3,4],[5,6,7,8]]},{"name":"Pig","coords":false}]},
          {"displayName":"Ash Plank","internalName":"Refined Ash Wood","type":"material","subType":"woodcutting"},
          {"displayName":"Wick","type":"weapon","subType":"bow","tier":"mythic","requirements":{"level":88},"sets":["Lanterns"]}
        ]
        """);
    private static final Catalogue C = Catalogue.parse(Map.of(
        "items", ITEMS,
        "sets", json("""
            {"Embers":{"bonuses":{"2":{"minor":{"walkSpeed":9},"major":[]}}}}
            """),
        "recipes", json("""
            [{"type":"food","skill":"cooking","level":{"minimum":8,"maximum":10},"materials":[{"item":"Refined Ash Wood","amount":2}]},
             {"type":"food","skill":"cooking","level":{"minimum":1,"maximum":3},"materials":[]},
             {"type":"bow","skill":"woodworking","level":{"minimum":10,"maximum":13},"materials":[]}]
            """),
        "markers", json("""
            [{"name":"South arch","icon":"City.png","x":"9","y":"0","z":"-10"}]
            """),
        "territories", json("""
            {"Gray plains":{"location":{"start":[2,-6],"end":[6,-8]}}}
            """),
        "nodes", json("""
            [{"resource":"ASH","level":1,"x":1,"y":2,"z":3},{"resource":"ASH","level":1,"x":4,"y":5,"z":6}]
            """),
        "events", json("""
            [{"name":"Fire fair","level":60,"location":[{"event":{"x":2,"y":3,"z":4}}]}]
            """),
        "raids", json("""
            [{"name":"The tank","type":"RAID","location":{"x":9,"y":2,"z":5},"rewards":[{"name":"Lanternfish","type":"ITEM"}]}]
            """),
        "camps", json("{broken")));

    private static int id(String name) {
        for (int i = 0; i < C.size(); i++) if (C.name(i).equals(name)) return i;
        throw new AssertionError(name);
    }

    @Test void parsesItemsAndLocationsEvenWithABrokenFeed() {
        assertEquals(Kind.WEAPON, C.kind(0));
        assertEquals(Tier.MYTHIC, C.tier(0));
        assertEquals(Tier.STAR3, C.tier(4));
        assertEquals(new Icon("example:rod", 44, "test", ""), C.icon(0));
        assertEquals(3, C.icon(1).model());
        assertEquals("hash", C.icon(2).skin());
        Details d = C.details(0);
        assertEquals("Glow", d.lore());
        assertEquals(List.of("Spark · Fire & light"), d.majors());
        assertTrue(d.notes().contains("2 pieces · Walk speed 9"));
        assertTrue(d.stats().contains(new Stat("1st spell cost", -7, -2, false, true)));
        assertTrue(d.stats().contains(new Stat("Main attack damage", 21, 21, true, true)));
        assertEquals(new Source("Flint Park", "Event / Merchant", 10, 20, 30, true, 40), d.sources().getFirst());
        var mobs = C.details(4).sources();
        assertFalse(mobs.getFirst().placed());
        assertEquals(new Source("Lark", "Mob", 5, 6, 7, true, 8), mobs.get(2));
        assertFalse(mobs.getLast().placed());
        assertEquals(-10, C.details(id("South arch")).sources().getFirst().z());
        assertEquals(-7, C.details(id("Gray plains")).sources().getFirst().z());
        assertEquals(3, C.details(id("Fire fair")).sources().getFirst().y());
        assertEquals(2, C.details(id("Ash")).sources().size());
        assertThrows(UnsupportedOperationException.class, mobs::clear);
    }

    @Test void cacheRoundTripAndVersion() throws IOException {
        var out = new ByteArrayOutputStream();
        C.write(out);
        byte[] bytes = out.toByteArray();
        Catalogue copy = Catalogue.read(new ByteArrayInputStream(bytes));
        assertEquals(C.size(), copy.size());
        for (int i = 0; i < C.size(); i++) {
            assertEquals(C.name(i), copy.name(i));
            assertEquals(C.kind(i), copy.kind(i));
            assertEquals(C.sub(i), copy.sub(i));
            assertEquals(C.level(i), copy.level(i));
            assertEquals(C.tier(i), copy.tier(i));
            assertEquals(C.icon(i), copy.icon(i));
            assertEquals(C.details(i), copy.details(i));
            assertEquals(C.emblem(i), copy.emblem(i));
            assertEquals(C.api(i), copy.api(i));
        }
        Catalogue partial = Catalogue.read(new ByteArrayInputStream(bytes, 0, bytes.length - 1));
        assertTrue(partial.size() > 0);
        bytes[3] = 9;
        assertThrows(IOException.class, () -> Catalogue.read(new ByteArrayInputStream(bytes)));
    }

    private final Search search = new Search(C);
    private final int[] out = new int[C.size()];

    private void results(String query, int... expected) {
        int n = search.run(query, out);
        assertArrayEquals(expected, Arrays.copyOf(out, n), query);
    }

    @Test void ranksAndFilters() {
        results("lantern", 0, 1, 2, 3, 6);
        results("bow mythic", 0, 6);
        results("mythic lvl>100 Bow", 0);
        assertEquals(List.of("Mythic", "Level over 100", "Bow"), search.understood());
        results("level 80-95", 6, 2);
        results("weapon lvl<=99", 6, 1);
        results("armour", 2);
        results("#strength", 0);
        results("#walkspeed>15", 0);
        results("#walkspeed>16");
        results("#1stspellcost<-6", 0);
        results("set:ember", 0, 2);
        results("@bob", 4);
        results("ingredient cooking", 4);
        results("ingredient @Lark", 4);
        results("main attack", 0);
        results("#Lantern", 0, 1, 2, 3, 6);
        results("lanterNfihs", 1);
        results("lanternfih", 1);
        results("lanternfishh", 1);
        results("larn");
        assertEquals(1, search.run("lantern", new int[1]));
        assertEquals(C.size(), search.run("", out));
    }

    @Test void withoutOrAndExact() {
        results("lantern -bow", 2);
        results("lantern -mythic", 1, 2, 3);
        results("weapon -lvl>99", 6, 1);
        results("weapon -#strength", 6, 3, 1);
        results("lantern -", 0, 1, 2, 3, 6);
        results("bow | armour", 0, 6, 3, 2, 1, id("Bow 10-13"));
        results("bow|armour", 0, 6, 3, 2, 1, id("Bow 10-13"));
        results("mythic bow lvl>100 | ingredient cooking", 0, 4);
        results("bow |", 0, 6, 3, 1, id("Bow 10-13"));
        assertEquals(C.size(), search.run("|", out));
        assertEquals(C.size(), search.run("\"", out));
        results("\"lantern\"", 0, 2);
        results("\"glow FIN\"", 4);
        results("\"antern\"");
        results("\"lanter\"");
        results("\"lanter", 0, 1, 2);
        results("-\"lantern\" weapon", 6, 3, 1);
        results("-larnternfishh mythic -bow");
        search.run("-bow lvl>90 | -\"ash\" armour", out);
        assertEquals(List.of("Without bow", "Level over 90", "or Without ash", "Armour"), search.understood());
    }

    @Test void itSaysWhichWordsItUnderstood() {
        search.run("mythic", out);
        assertArrayEquals(new int[] {8, 11, 12, 19}, search.known("lantern bow lvl>100"));
        assertArrayEquals(new int[] {0, 9, 10, 14, 15, 16, 17, 24}, search.known("level 100 -ash | \"a | b\""));
        assertArrayEquals(new int[0], search.known("lantern fish"));
        assertEquals(List.of("Mythic"), search.understood(), "and forgets nothing");
    }

    @Test void linksOnlyCompatibleRecipesAndNearbySlots() {
        var r = new Relations(C);
        int recipe = id("Food 8-10");
        assertArrayEquals(new int[]{recipe}, r.uses(4));
        assertArrayEquals(new int[]{recipe}, r.uses(5));
        assertArrayEquals(new int[]{5}, r.from(recipe));
        assertArrayEquals(new int[]{id("Ash")}, r.from(5));
        assertArrayEquals(new int[]{id("Bobby"), id("Lark"), id("Pig")}, r.from(4));
        assertArrayEquals(new int[]{id("The tank")}, r.from(1));
        assertArrayEquals(new int[]{2}, r.together(0));
        assertArrayEquals(new int[]{3, 1}, r.rivals(0));
    }

    @Test void warmQueriesAllocateNothing() {
        var bean = (ThreadMXBean) ManagementFactory.getThreadMXBean();
        long thread = Thread.currentThread().threadId();
        String[] queries = {"a", "lantern", "mythic bow", "lvl>100", "level 80-95", "#strength", "#walkspeed>15",
            "@bob", "set:ember", "lanternfihs", "bad:filter", "lANteRN fish", "", "bow | armour -mythic", "\"lantern bow\" -lvl>90"};
        int total = 0;
        long before = 0;
        for (int i = 0; i < 40000; i++) {
            if (i == 30000) before = bean.getThreadAllocatedBytes(thread);
            total += search.run(queries[i % queries.length], out);
        }
        long bytes = bean.getThreadAllocatedBytes(thread) - before;
        assertTrue(total > 0);
        assertEquals(0, bytes);
    }

    @Test
    void theStartListIsWhatAnEmptySearchFindsShelfByShelf() {
        for (Catalogue all : List.of(C, Invented.catalogue())) {
            Library.Snapshot data = new Library.Snapshot(all, new Search(all), new Relations(all), null, 1);
            int[] found = new int[all.size()];
            assertEquals(all.size(), data.search().run("", found));
            for (Set<Kind> kinds : List.of(Results.ALL, Results.ITEMS, Set.of(Kind.WEAPON))) {
                int[] wanted = Arrays.stream(found).filter(id -> kinds.contains(all.kind(id))).boxed().sorted(Comparator.comparing(all::kind)).mapToInt(id -> id).toArray();
                assertArrayEquals(wanted, new Results().of(data, " ", kinds));
            }
        }
    }
}
