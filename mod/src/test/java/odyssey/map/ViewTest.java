package odyssey.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
}
