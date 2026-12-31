package odyssey.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import odyssey.preview.Scratch;
import odyssey.ui.Chart;
import org.junit.jupiter.api.Test;

final class TilesTest {
    private static Terrain everywhere() throws IOException { return Terrain.build(Scratch.folder(), List.of(), Scratch.folder(), picture -> null, () -> true); }

    private static int frames(Tiles tiles, Chart chart, View view, int dot, int wide, int tall) {
        for (int frame = 1; frame < 400; frame++) {
            view.aim(0, true, dot);
            tiles.show(chart, view, 0, 0, wide * dot, tall * dot);
            Worker.finish();
            tiles.send((pixels, x, y, side) -> {});
            if (tiles.settled()) return frame;
        }
        return Integer.MAX_VALUE;
    }

    @Test
    void theRightTilesArriveAtEveryScaleAndZoom() throws IOException {
        for (int dot = 1; dot <= 8; dot++) {
            View view = new View();
            Chart chart = new Chart(view);
            Tiles tiles = new Tiles(everywhere());
            view.room(new View.Room(0, 0, 446, 245, 0));
            for (double far : new double[] {.875, -.625, -1.125, -1.625, -2.125, -2.625, -3.125, -3.625, -2.125, .375, -3.125}) {
                view.place(0, -3000, far);
                int frames = frames(tiles, chart, view, dot, 446, 245);
                assertTrue(frames < 90, "at scale " + dot + " and zoom " + far + " after " + frames + " frames");
            }
        }
    }

    @Test
    void whatWasOnItsWayWhenTheLandWasTurnedOffNeverArrives() throws IOException {
        View view = new View();
        Chart chart = new Chart(view);
        Tiles tiles = new Tiles(everywhere());
        view.room(new View.Room(0, 0, 446, 245, 0));
        view.place(0, -3000, -1);
        view.aim(0, true, 2);
        tiles.show(chart, view, 0, 0, 892, 490);
        Worker.finish();
        tiles.forget();
        int[] sent = {0};
        for (int i = 0; i < 10; i++) tiles.send((pixels, x, y, side) -> sent[0]++);
        assertEquals(0, sent[0]);
        assertTrue(frames(tiles, chart, view, 2, 446, 245) < 90, "and it still loads afterwards");
    }
}
