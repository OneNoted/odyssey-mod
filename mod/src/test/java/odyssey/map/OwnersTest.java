package odyssey.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import odyssey.map.World.Land;
import odyssey.preview.Invented;
import odyssey.ui.Thing;
import org.junit.jupiter.api.Test;

final class OwnersTest {
    private static final String GUILD = "{\"id\":\"a\",\"name\":\"Flint\",\"prefix\":\"FL\",\"color\":null}";

    private static Owners read(String more) {
        return Owners.read("{\"guilds\":[" + GUILD + "],\"territories\":[{\"name\":\"Ridge\",\"guild\":0,\"since\":1000,\"hq\":true" + more + "}]}");
    }

    @Test
    void anOlderServerLeavesTheNewFieldsOut() {
        Owners.Hold old = read("").of("Ridge");
        assertEquals(new Owners.Hold(0, 1000, true, -1, -1, List.of(), List.of(), List.of(), List.of()), old);
        assertEquals(List.of(), old.things());
        assertEquals(old, read(",\"treasury\":null,\"production\":null,\"limit\":[1,2]").of("Ridge"));
        assertEquals(-1, read("").guild("Unknown"));
    }

    @Test
    void whatATerritoryMakesAndTwiceTheUsualIsShownTwice() {
        Owners.Hold hold = read(",\"treasury\":4,\"defences\":0,\"production\":[9900,0,39600,79200,0],\"base\":[18000,7200,3600,7200,7200],\"stored\":[1,2,3,4,5],\"limit\":[9,9,9,9,9]").of("Ridge");
        assertEquals(List.of(Thing.EMERALD, Thing.WOOD, Thing.FISH, Thing.FISH), hold.things());
        assertEquals(List.of(Thing.WOOD), read(",\"production\":[316800,0,79200,0,0]").of("Ridge").things(), "upgrades alone never make it double");
        assertEquals(List.of(4, 0, 3), List.of(hold.treasury(), hold.defences(), hold.stored().get(2)));
        assertEquals(Owners.MIXED, Owners.resource(hold));
    }

    @Test
    void aFreshCaptureIsSafeForTenMinutes() {
        Owners fresh = read("");
        assertEquals(List.of(600L, 600L, 1L, 0L), List.of(fresh.of("Ridge").safe(990), fresh.of("Ridge").safe(1000), fresh.of("Ridge").safe(1599), fresh.of("Ridge").safe(1600)));
        assertEquals(1600, fresh.next(1200));
        assertTrue(fresh.next(1600) > 1L << 40);
    }

    @Test
    void onlyWhatIsDrawnCountsAsAChange() {
        assertTrue(read(",\"stored\":[1,1,1,1,1]").looksLike(read(",\"stored\":[2,1,1,1,1]")));
        assertFalse(read(",\"treasury\":1").looksLike(read(",\"treasury\":2")));
        assertFalse(read("").looksLike(Owners.NONE));
    }

    @Test
    void aBrokenListIsRefused() {
        assertThrows(RuntimeException.class, () -> Owners.read("{\"guilds\":[],\"territories\":[{\"name\":\"A\",\"guild\":4,\"since\":null,\"hq\":false}]}"));
        assertThrows(RuntimeException.class, () -> Owners.read("[]"));
    }

    @Test
    void theWayToTheHeadquartersStaysOnOwnLand() {
        World world = new World(Invented.catalogue());
        Owners owners = Invented.owners();
        int found = 0;
        for (Land land : world.lands) {
            List<Land> way = world.route(land, owners);
            if (way.isEmpty()) continue;
            found++;
            assertEquals(land, way.getFirst());
            assertTrue(owners.of(way.getLast().name()).hq());
            for (int i = 0; i < way.size(); i++) {
                assertEquals(owners.guild(land.name()), owners.guild(way.get(i).name()));
                if (i > 0) assertTrue(way.get(i - 1).links().contains(way.get(i).name()));
            }
        }
        assertTrue(found > 4, found + " ways");
    }

    @Test
    void timesAndAmountsAreShort() {
        assertEquals(List.of("0", "9,999", "12k", "399k"), List.of(Owners.amount(0), Owners.amount(9999), Owners.amount(12_000), Owners.amount(399_974)));
        assertEquals(List.of("just now", "5 min", "3 h", "47 h", "2 days"), List.of(Owners.ago(100, 90), Owners.ago(0, 300), Owners.ago(0, 3 * 3600 + 5), Owners.ago(0, 47 * 3600), Owners.ago(0, 48 * 3600)));
    }
}
