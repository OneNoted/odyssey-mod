package odyssey;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import odyssey.map.MapView;
import odyssey.map.Worker;
import odyssey.map.WorldMap;
import odyssey.preview.Preview;
import odyssey.ui.Chart;
import org.junit.jupiter.api.Test;

final class ReadyTest {
    @Test
    void theMapIsCompleteInItsFirstFrameWhenAnotherPageWasOpenBefore() {
        Preview.Stage stage = new Preview.Stage(Screen.letters(), 2, Screen.MAIN, Screen.ACCENT, true);
        stage.lookup("", 70, 105);
        WorldMap map = WorldMap.get();
        for (int i = 0; i < 400 && !map.settled(); i++) {
            assertTrue(map.ahead(stage.ui));
            Worker.finish();
            if (map.tiles() != null) map.tiles().send((pixels, x, y, side) -> {});
        }
        assertTrue(map.settled());
        double x = map.view.x(), z = map.view.z(), far = map.view.far();
        stage.ui.open(new MapView(), 1);
        stage.frame(1);
        assertTrue(map.settled(), "nothing is missing in the first frame");
        assertTrue(map.chart.count() > Chart.FIRST + 100);
        assertTrue(map.tiles().shown() > 0);
        assertEquals(x, map.view.x());
        assertEquals(z, map.view.z());
        assertEquals(far, map.view.far());
    }

    @Test
    void theOwnersComeWhileNothingMovesAndOnlyOnceTheMapIsOpen() throws InterruptedException {
        var asked = new java.util.concurrent.atomic.AtomicInteger();
        odyssey.map.Claims.start(tag -> {
            asked.incrementAndGet();
            return new odyssey.map.Claims.Answer(200, "one", "{\"guilds\":[{\"id\":\"a\",\"name\":\"Flint\",\"prefix\":\"FL\",\"color\":1193046}],\"territories\":[]}");
        });
        try {
            MapView.prepare();
            Worker.finish();
            Preview.Stage stage = new Preview.Stage(Screen.letters(), 2, Screen.MAIN, Screen.ACCENT, true);
            stage.lookup("", 70, 105);
            WorldMap map = WorldMap.get();
            for (int i = 0; i < 20; i++) map.ahead(stage.ui);
            assertEquals(0, asked.get(), "nobody has opened the map yet");
            stage.ui.open(new MapView(), 1);
            for (int i = 0; i < 500 && map.owners().guilds().isEmpty(); i++) {
                stage.frame(1);
                Thread.sleep(5);
            }
            assertEquals("Flint", map.owners().guilds().getFirst().name());
            assertEquals(1, asked.get());
        } finally {
            odyssey.map.Claims.start((odyssey.map.Claims.Web) null);
            WorldMap.owned(odyssey.map.Owners.NONE);
        }
    }
}
