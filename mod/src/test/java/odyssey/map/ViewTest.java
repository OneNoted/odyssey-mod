package odyssey.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import odyssey.preview.Invented;
import org.junit.jupiter.api.Test;

final class ViewTest {
    private static View view() {
        View view = new View();
        view.room(0, 0, 446, 245);
        view.bounds(-2560, -6656, 2048, 0);
        view.place(0, -3000, -2.1);
        return view;
    }

    @Test
    void zoomingKeepsTheLandUnderThePointer() {
        View view = view();
        double x = view.worldX(100), z = view.worldZ(200);
        view.zoom(2, 100, 200, 0);
        for (float now = 0; now < 1; now += .013f) {
            view.update(now, false);
            assertEquals(x, view.worldX(100), 1e-6);
            assertEquals(z, view.worldZ(200), 1e-6);
        }
        assertEquals(view.far(), View.snap(view.far()), 1e-9);
    }

    @Test
    void nothingJumpsWhenAMoveIsInterrupted() {
        View view = view();
        view.take(0);
        for (int i = 1; i < 20; i++) view.pull(6, 3, i / 60f);
        view.leave(20 / 60f);
        double[] last = {view.x(), view.z(), view.far()};
        for (int i = 20; i < 500; i++) {
            float now = i / 60f;
            if (i == 40) view.zoom(3, 50, 50, now);
            if (i == 44) view.zoom(-1, 300, 80, now);
            if (i == 50) view.fly(-1500, -800, -.6, now);
            if (i == 90) view.take(now);
            if (i == 95) view.leave(now);
            if (i == 100) view.fly(1200, -5000, -.6, now);
            view.update(now, false);
            assertTrue(Math.abs(view.far() - last[2]) < .25, "zoom jumps at " + i);
            assertTrue(Math.hypot(view.x() - last[0], view.z() - last[1]) * view.scale() < 60, "the land jumps at " + i + " by " + Math.hypot(view.x() - last[0], view.z() - last[1]) * view.scale());
            last = new double[] {view.x(), view.z(), view.far()};
        }
        assertEquals(1200, view.x(), 1e-6);
        assertEquals(-5000, view.z(), 1e-6);
    }

    @Test
    void textNeverOverlapsAtAnyZoomEvenInAWiderFont() {
        World world = new World(Invented.catalogue());
        Layout layout = new Layout(world, List.of(), null, true, true, null, EnumSet.allOf(World.Layer.class), text -> text.length() * 8);
        int names = 0;
        for (double far = -6; far < 1; far += .0625) {
            int band = Layout.band(far);
            double scale = Math.pow(2, far);
            List<double[]> boxes = new ArrayList<>();
            for (int i = 0; i < layout.pieces.size(); i++) {
                Layout.Piece piece = layout.pieces.get(i);
                if (band < piece.from() || band > layout.ends[i]) continue;
                double x = piece.x() * scale, z = piece.z() * scale;
                int wide = piece.text().length() * 8;
                boolean mark = piece.owner() instanceof World.Spot && piece.down() == 0;
                if (mark) boxes.add(new double[] {x - 7, z - 7, x + 7 + 5 * piece.behind().size(), z + 7});
                else {
                    boxes.add(new double[] {x - wide / 2.0, z + piece.down(), x + wide / 2.0, z + piece.down() + 8});
                    names++;
                }
            }
            for (int i = 0; i < boxes.size(); i++) for (int j = 0; j < i; j++) {
                double[] a = boxes.get(i), b = boxes.get(j);
                assertTrue(a[0] >= b[2] || b[0] >= a[2] || a[1] >= b[3] || b[1] >= a[3], "two things overlap at zoom " + far);
            }
        }
        assertTrue(names > 500, names + " names");
    }

    @Test
    void aNameStepsAsideForThePlayersArrow() {
        World world = new World(Invented.catalogue());
        int stayed = 0;
        for (World.Land land : world.lands.subList(0, 30)) for (double[] me : new double[][] {{land.x(), land.z()}, {land.x() + 9, land.z() - 4}}) {
            Layout layout = new Layout(world, List.of(), me, true, true, null, EnumSet.noneOf(World.Layer.class), text -> text.length() * 6);
            for (int i = 0; i < layout.pieces.size(); i++) {
                Layout.Piece piece = layout.pieces.get(i);
                int half = piece.text().length() * 3;
                for (double far = Math.max(-6, Layout.low(piece.from())); far < Math.min(1, Layout.high(layout.ends[i])); far += .0625) {
                    double scale = Math.pow(2, far), x = (piece.x() - me[0]) * scale, z = (piece.z() - me[1]) * scale + piece.down();
                    assertTrue(Math.abs(x) >= 6 + half || z >= 6 || z + 8 <= -6, piece.text() + " lies under the arrow at zoom " + far);
                }
                if (piece.owner() == land && layout.ends[i] >= Layout.band(.4)) stayed++;
            }
        }
        assertEquals(60, stayed, "and close up every name is still there");
    }

    @Test
    void theNearestPlaceIsNotNamedTwice() {
        World world = new World(Invented.catalogue());
        World.Spot near = world.nearest(World.Layer.DUNGEONS, -500, -2300);
        for (double[] me : new double[][] {null, {-500, -2300}}) {
            Layout layout = new Layout(world, List.of(), me, true, true, World.Layer.DUNGEONS, EnumSet.of(World.Layer.DUNGEONS), text -> text.length() * 6);
            assertEquals(me == null, layout.pieces.stream().anyMatch(piece -> piece.owner() == near && piece.text().equals(near.name())));
        }
    }

    @Test
    void theViewIsNeverStuckWhenTheClockStartsAgain() {
        List<java.util.function.Consumer<View>> moves = List.of(view -> view.fly(1200, -5000, -.6, 90), view -> view.zoom(3, 100, 100, 90), view -> view.pan(300, 0, 90), view -> view.take(90));
        for (int i = 0; i < moves.size(); i++) {
            View view = view();
            moves.get(i).accept(view);
            view.update(90.1, false);
            view.update(0, false);
            assertEquals(view.far(), View.snap(view.far()), 1e-9, "move " + i);
            if (i == 0) assertEquals(1200, view.x(), 1e-9);
            double x = view.x();
            view.update(.5, false);
            assertEquals(x, view.x(), 1e-9, "move " + i + " goes on by itself");
            view.fly(-900, -2000, -.6, 1);
            view.update(4, false);
            assertEquals(-900, view.x(), 1e-9, "move " + i + " blocks the next");
        }
    }
}
