package odyssey.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

final class ViewTest {
    private static View view() {
        View view = new View();
        view.room(new View.Room(0, 0, 446, 245, 0));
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
    void theWholeWorldAndWhatIsShownStandClearOfTheBarAndThePanels() {
        View view = new View();
        view.room(new View.Room(0, 0, 446, 245, 34));
        view.all();
        World world = new World(null);
        world.minZ = -6656;
        view.bounds(world);
        assertTrue((-6656 - view.worldZ(0)) * view.scale() >= 34 && (view.worldZ(245)) * view.scale() >= 0, "it is fitted again when the world gets larger");
        view.aside(190);
        view.show(300, -1500, -1, 0);
        view.update(9, false);
        assertEquals((446 - 190) / 2.0, (300 - view.worldX(0)) * view.scale(), 1e-6);
        assertEquals(34 + (245 - 34) / 2.0, (-1500 - view.worldZ(0)) * view.scale(), 1e-6);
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
