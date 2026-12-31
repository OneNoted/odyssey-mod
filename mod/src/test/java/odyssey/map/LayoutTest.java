package odyssey.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import odyssey.map.World.Land;
import odyssey.map.World.Layer;
import odyssey.map.World.Spot;
import odyssey.preview.Invented;
import odyssey.ui.Thing;
import org.junit.jupiter.api.Test;

final class LayoutTest {
    private static final double[] ME = {-500, -2300};
    private final World world = new World(Invented.catalogue());
    private final Owners owners = Invented.owners();

    private Layout layout(Owners owners, Layer only, Set<Layer> layers, double[] me, int letter) {
        Sketch.Show show = new Sketch.Show(world, owners, -9, -9, true, only, layers, me, 1000, WorldMap.Tint.GUILD, null, 1, true);
        return new Layout(show, new Areas(world, owners), text -> text.length() * letter);
    }

    private static double[] box(Layout.Piece piece, double scale) {
        double x = piece.at.x() * scale, z = piece.at.z() * scale;
        if (piece.at.rows().isEmpty()) return new double[] {x - 7, z - 7, x + 7 + 5 * piece.at.behind().size(), z + 7};
        return new double[] {x - piece.wide / 2.0, z + piece.at.down() + 1, x + piece.wide / 2.0, z + piece.at.down() + piece.tall - 1};
    }

    private static boolean meet(double[] a, double[] b) { return a[0] < b[2] && b[0] < a[2] && a[1] < b[3] && b[1] < a[3]; }

    @Test
    void nothingOverlapsAtAnyZoomEvenInAWiderFont() {
        for (Owners who : List.of(owners, Owners.NONE)) {
            Layout layout = layout(who, null, EnumSet.allOf(Layer.class), ME, 8);
            int names = 0;
            for (double far = -6; far < 1; far += .0625) {
                int band = Layout.band(far);
                double scale = Math.pow(2, far);
                List<Layout.Piece> here = layout.pieces.stream().filter(piece -> band >= piece.from && band <= piece.to).toList();
                List<double[]> boxes = new ArrayList<>(here.stream().map(piece -> box(piece, scale)).toList());
                for (int i = 0; i < boxes.size(); i++) for (int j = 0; j < i; j++) {
                    assertTrue(!meet(boxes.get(i), boxes.get(j)), here.get(i).at.rows() + " and " + here.get(j).at.rows() + " overlap at zoom " + far);
                }
                names += (int) here.stream().filter(piece -> piece.at.owner() instanceof Land).count();
            }
            assertTrue(names > 500, names + " names");
        }
    }

    @Test
    void aNameThatSlidesStaysInItsTerritoryAndMeetsNothing() {
        Layout layout = layout(owners, null, EnumSet.allOf(Layer.class), null, 6);
        int slides = 0;
        for (Layout.Piece piece : layout.pieces) if (piece.at.owner() instanceof Land land) for (int band = piece.from; band <= piece.to; band++) {
            int at = band;
            double scale = Math.pow(2, Layout.LOWEST + band * Layout.HALF);
            double[] box = box(piece, scale), free = {box[0] - piece.room[0], box[1] - piece.room[1], box[2] + piece.room[2], box[3] + piece.room[3]};
            if (Arrays.stream(piece.room).sum() > 0) assertTrue(free[0] >= land.x0() * scale - 9 && free[2] <= land.x1() * scale + 9, land.name());
            for (Layout.Piece other : layout.pieces) {
                if (other == piece || at < other.from || at > other.to) continue;
                assertTrue(!meet(free, box(other, scale)), land.name() + " slides over " + other.at.owner() + " at " + at + " " + Arrays.toString(box) + Arrays.toString(piece.room) + Arrays.toString(box(other, scale)));
            }
            slides += Arrays.stream(piece.room).sum() > 20 ? 1 : 0;
        }
        assertTrue(slides > 50, slides + " can slide");
    }

    @Test
    void prefixesFromAfarNamesCloseUpAndACrownOnEveryHeadquarters() {
        Layout layout = layout(owners, null, EnumSet.of(Layer.GUILDS), null, 6);
        for (Layout.Piece piece : layout.pieces) {
            boolean far = piece.to < Layout.band(Layout.NAMES);
            if (piece.at.owner() instanceof Owners.Guild guild) assertEquals(List.of(guild.prefix()), piece.at.rows().stream().map(Layout.Row::text).toList());
            if (piece.at.owner() instanceof Owners.Guild) assertTrue(far);
            if (!(piece.at.owner() instanceof Land land)) continue;
            boolean crown = piece.at.rows().stream().anyMatch(row -> row.things().contains(Thing.GUILD));
            assertEquals(owners.of(land.name()) != null && owners.of(land.name()).hq(), crown, land.name());
        }
        for (Land land : world.lands) {
            assertTrue(layout.pieces.stream().anyMatch(piece -> piece.at.owner() == land && piece.to == Layout.BANDS - 1 && piece.at.rows().stream().anyMatch(row -> row.text().equals(land.lines().getFirst()))), land.name());
        }
    }

    @Test
    void fromAfarEachGuildIsNamedOncePerRegion() {
        Areas areas = new Areas(world, owners);
        Layout layout = layout(owners, null, EnumSet.of(Layer.GUILDS), null, 6);
        for (int band = 0; band < 3; band++) {
            int at = band;
            List<String> named = layout.pieces.stream().filter(piece -> piece.at.owner() instanceof Owners.Guild && at >= piece.from && at <= piece.to).map(piece -> piece.at.rows().getFirst().text()).toList();
            List<String> regions = areas.regions(40 / Math.pow(2, Layout.LOWEST + band * Layout.HALF)).stream().map(tag -> tag.guild().prefix()).toList();
            for (String prefix : named) assertTrue(Collections.frequency(named, prefix) <= Collections.frequency(regions, prefix), prefix + " in " + named + " at " + band);
            assertTrue(named.size() >= 2, named.toString());
        }
        assertTrue(areas.regions(1000).size() < areas.regions(Areas.NEAR).size());
    }

    @Test
    void theNearestPlaceIsNotNamedTwice() {
        Spot near = world.nearest(Layer.DUNGEONS, ME[0], ME[1]);
        for (double[] me : new double[][] {null, ME}) {
            Layout layout = layout(Owners.NONE, Layer.DUNGEONS, EnumSet.of(Layer.DUNGEONS), me, 6);
            assertEquals(me == null, layout.pieces.stream().anyMatch(piece -> piece.at.owner() == near && !piece.at.rows().isEmpty()));
        }
    }

    @Test
    void everyPlaceHasAPictureAndAGroupShowsUpToTwoOthers() {
        String[][] kinds = {{"Forge", "Merchant key forge", "KEY"}, {"Item Upgrader", "Merchant other", "UPGRADER"}, {"Cheese Merchant", "Merchant other", "STALL"},
            {"Mount", "Merchant horse", "MOUNT"}, {"Tailor", "Profession tailoring", "TAILORING"}, {"Camp", "Camp", "CAMP"}};
        for (String[] kind : kinds) assertEquals(Thing.valueOf(kind[2]), world.thing(new Spot(0, kind[0], kind[1], Layer.TOWN, 0, 0, 0)), kind[0]);
        int groups = 0;
        for (List<Layout.Mark> marks : layout(owners, null, EnumSet.allOf(Layer.class), null, 6).marks) for (Layout.Mark mark : marks) {
            assertTrue(mark.behind().size() <= 2 && mark.count() > 1 == !mark.behind().isEmpty(), mark.toString());
            if (mark.count() > 1) groups++;
        }
        assertTrue(groups > 50);
    }
}
