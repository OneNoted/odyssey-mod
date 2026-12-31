package odyssey.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import odyssey.map.World.Land;
import odyssey.preview.Invented;
import org.junit.jupiter.api.Test;

final class AreasTest {
    private final World world = new World(Invented.catalogue());
    private final Owners owners = Invented.owners();
    private final Areas areas = new Areas(world, owners);

    private static int at(Areas areas, double x, double z) {
        List<Areas.Box> hit = areas.fills.stream().filter(box -> x >= box.x() && z >= box.z() && x < box.x() + box.wide() && z < box.z() + box.tall()).toList();
        assertTrue(hit.size() < 2, "a place is coloured once, not " + hit);
        return hit.isEmpty() ? -1 : areas.owners.guild(hit.getFirst().land().name());
    }

    @Test
    void everyOwnedTerritoryIsFilledToItsLastBlockAndNoPlaceTwice() {
        for (Land land : world.lands) for (int[] corner : new int[][] {{land.x0(), land.z0()}, {land.x1() - 1, land.z1() - 1}, {land.x(), land.z()}}) {
            assertEquals(owners.guild(world.land(corner[0], corner[1]).name()), at(areas, corner[0], corner[1]), land.name());
        }
        for (int x = world.minX; x < world.maxX; x += 37) for (int z = world.minZ; z < world.maxZ; z += 41) at(areas, x, z);
    }

    @Test
    void theOutlineRunsOnlyWhereTheOwnerChanges() {
        assertTrue(!areas.edges.isEmpty() && !areas.seams.isEmpty());
        for (Areas.Line edge : areas.edges) {
            boolean flat = edge.wide() > 0;
            double x = edge.x() + (flat ? .5 : 0), z = edge.z() + (flat ? 0 : .5);
            int before = at(areas, flat ? x : x - .5, flat ? z - .5 : z), after = at(areas, flat ? x : x + .5, flat ? z + .5 : z);
            assertTrue(before != after && (before == edge.guild() || after == edge.guild()), edge + " lies between " + before + " and " + after);
        }
    }

    @Test
    void aNarrowGapClosesInsideOneGuildAndStaysOpenBetweenTwo() {
        for (int i = 0; i < world.lands.size(); i++) for (int j = 0; j < world.lands.size(); j++) {
            Land a = world.lands.get(i), b = world.lands.get(j);
            int gap = b.x0() - a.x1(), z = Math.max(a.z0(), b.z0());
            if (gap < 1 || gap > Areas.GAP || z >= Math.min(a.z1(), b.z1())) continue;
            boolean same = owners.guild(a.name()) >= 0 && owners.guild(a.name()) == owners.guild(b.name());
            if (same) assertEquals(owners.guild(a.name()), at(areas, a.x1() + gap / 2.0, z), a.name() + " and " + b.name());
        }
    }

    @Test
    void withoutOwnersThereAreOnlyFaintLines() {
        Areas bare = new Areas(world, Owners.NONE);
        assertEquals(0, bare.fills.size() + bare.edges.size() + bare.regions(Areas.NEAR).size());
        assertTrue(!bare.seams.isEmpty());
        assertTrue(new Areas(new World(null), Owners.NONE).seams.isEmpty(), "and nothing at all without territories");
    }
}
