package odyssey.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import odyssey.preview.Invented;
import org.junit.jupiter.api.Test;

final class AreasTest {
    private final World world = new World(Invented.catalogue());

    private Owners owners(int guilds) {
        String all = IntStream.range(0, guilds).mapToObj(i -> "{\"id\":\"" + i + "\",\"name\":\"Guild " + i + "\",\"prefix\":\"G" + i + "\",\"color\":" + (i + 1) * 0x223344 + ",\"new\":1}").collect(Collectors.joining(","));
        String lands = IntStream.range(0, world.lands.size()).mapToObj(i -> "{\"name\":\"" + world.lands.get(i).name() + "\",\"guild\":" + (i % 9 == 0 ? "null" : world.lands.get(i).x() < -600 ? 0 : guilds - 1) + ",\"since\":null,\"hq\":false}").collect(Collectors.joining(","));
        return Owners.read("{\"guilds\":[" + all + "],\"territories\":[" + lands + "]}");
    }

    private static int at(Areas areas, int x, int z) {
        List<Areas.Box> hit = areas.fills.stream().filter(box -> x >= box.x() && z >= box.z() && x < box.x() + box.wide() && z < box.z() + box.tall()).toList();
        assertTrue(hit.size() < 2, "a place is tinted once, not " + hit);
        return hit.isEmpty() ? -1 : hit.getFirst().guild();
    }

    @Test
    void everyTerritoryHasTheColourOfItsOwnerAndNoPlaceTwoColours() {
        Owners owners = owners(3);
        Areas areas = new Areas(world, owners);
        for (World.Land land : world.lands) assertEquals(owners.guild(land.name()), at(areas, land.x(), land.z()), land.name());
        for (int x = world.minX; x < world.maxX; x += 37) for (int z = world.minZ; z < world.maxZ; z += 41) at(areas, x, z);
    }

    @Test
    void theEdgeRunsOnlyWhereTheOwnerChanges() {
        Areas areas = new Areas(world, owners(3));
        assertTrue(!areas.edges.isEmpty() && !areas.seams.isEmpty());
        for (Areas.Line edge : areas.edges) {
            int half = Areas.CELL / 2, x = edge.x() + (edge.wide() > 0 ? half : 0), z = edge.z() + (edge.wide() > 0 ? 0 : half);
            int before = edge.wide() > 0 ? at(areas, x, z - half) : at(areas, x - half, z), after = edge.wide() > 0 ? at(areas, x, z + half) : at(areas, x + half, z);
            assertTrue(before != after && (before == edge.guild() || after == edge.guild()), edge + " lies between " + before + " and " + after);
        }
    }

    @Test
    void theLabelStandsInItsOwnArea() {
        Areas areas = new Areas(world, owners(2));
        assertTrue(!areas.labels.isEmpty());
        for (Areas.Label label : areas.labels) assertEquals(label.guild(), at(areas, label.x(), label.z()));
    }

    @Test
    void withoutOwnersThereAreOnlyFaintLines() {
        Areas areas = new Areas(world, Owners.NONE);
        assertEquals(0, areas.fills.size() + areas.edges.size() + areas.labels.size());
        assertTrue(!areas.seams.isEmpty());
    }

    @Test
    void aBrokenListIsRefused() {
        assertThrows(RuntimeException.class, () -> Owners.read("{\"guilds\":[],\"territories\":[{\"name\":\"A\",\"guild\":4,\"since\":null,\"hq\":false}]}"));
        assertThrows(RuntimeException.class, () -> Owners.read("[]"));
        Owners some = Owners.read("{\"guilds\":[{\"id\":\"a\",\"name\":\"A\",\"prefix\":\"A\",\"color\":null}],\"territories\":[{\"name\":\"Ridge\",\"guild\":0,\"since\":1760000000,\"hq\":true}]}");
        assertEquals(new Owners.Hold(0, 1760000000, true), some.of("Ridge"));
        assertEquals(-1, some.guild("Unknown"));
    }

    @Test
    void onTheWholeWorldThePrefixesStandAloneAndPinsComeInCloser() {
        Areas areas = new Areas(world, owners(3));
        var all = java.util.EnumSet.allOf(World.Layer.class);
        Layout with = new Layout(world, areas.labels, null, true, true, null, all, text -> text.length() * 6), off = new Layout(world, areas.labels, null, false, true, null, all, text -> text.length() * 6);
        assertTrue(with.marks.get(Layout.band(-4.7)).isEmpty());
        assertTrue(with.pieces.stream().anyMatch(piece -> piece.owner() instanceof Areas.Label && piece.from() <= Layout.band(-4.7)));
        assertTrue(!with.marks.get(Layout.band(-3)).isEmpty());
        assertTrue(!off.marks.get(Layout.band(-4.7)).isEmpty(), "without territories the pins are there from the start");
    }

    @Test
    void everyPlaceHasAPictureAndAGroupShowsUpToTwoOthers() {
        World.Spot forge = new World.Spot(0, "Forge", "Merchant key forge", World.Layer.TOWN, 0, 0, 0), upgrader = new World.Spot(0, "Item Upgrader", "Merchant other", World.Layer.TOWN, 0, 0, 0), cheese = new World.Spot(0, "Cheese Merchant", "Merchant other", World.Layer.TOWN, 0, 0, 0), strange = new World.Spot(0, "Unobtainium", "Gathering", World.Layer.GATHERING, 0, 0, 0);
        assertEquals(List.of(odyssey.ui.Thing.KEY, odyssey.ui.Thing.UPGRADER, odyssey.ui.Thing.STALL, odyssey.ui.Thing.ORE), java.util.stream.Stream.of(forge, upgrader, cheese, strange).map(world::thing).toList());
        Layout all = new Layout(world, List.of(), null, true, true, null, java.util.EnumSet.allOf(World.Layer.class), text -> text.length() * 6);
        int groups = 0;
        for (List<Layout.Mark> marks : all.marks) for (Layout.Mark mark : marks) {
            assertTrue(mark.behind().size() <= 2);
            assertEquals(mark.count() > 1, !mark.behind().isEmpty(), mark.toString());
            assertEquals(mark.behind().size(), java.util.Set.copyOf(mark.behind()).size());
            if (mark.count() > 1) groups++;
        }
        assertTrue(groups > 50);
    }
}
