package odyssey.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import odyssey.ui.Chart;
import org.junit.jupiter.api.Test;

final class TilesTest {
    private static final Source EVERYWHERE = new Source() {
        @Override
        public Grid grid() { return Painted.GRID; }
        @Override
        public boolean has(int tile) { return true; }
        @Override
        public int version(int tile) { return 1; }
        @Override
        public void read(int level, int column, int row, ByteBuffer out) { out.clear(); }
    };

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
    void theRightTilesArriveAtEveryScaleAndZoom() {
        for (int dot = 1; dot <= 8; dot++) {
            View view = new View();
            Chart chart = new Chart(view);
            Tiles tiles = new Tiles(EVERYWHERE);
            view.room(0, 0, 446, 245);
            for (double far : new double[] {.875, -.625, -1.125, -1.625, -2.125, -2.625, -3.125, -3.625, -2.125, .375, -3.125}) {
                view.place(0, -3000, far);
                int frames = frames(tiles, chart, view, dot, 446, 245);
                assertTrue(frames < 90, "at scale " + dot + " and zoom " + far + " after " + frames + " frames");
            }
        }
    }

    @Test
    void whatWasOnItsWayWhenTheLandWasTurnedOffNeverArrives() {
        View view = new View();
        Chart chart = new Chart(view);
        Tiles tiles = new Tiles(EVERYWHERE);
        view.room(0, 0, 446, 245);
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
