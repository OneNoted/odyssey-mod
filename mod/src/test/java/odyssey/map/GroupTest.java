package odyssey.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import odyssey.preview.Letters;
import odyssey.preview.Preview;
import odyssey.settings.Settings;
import odyssey.ui.Key;
import odyssey.ui.Paint;
import org.junit.jupiter.api.Test;

final class GroupTest {
    @Test
    void aGroupNamesAllItsPlacesAndLetsYouChooseAnyOfThem() throws Exception {
        Settings.MAP_LIST.write("shut,gathering");
        Preview.Stage stage = new Preview.Stage(Letters.own(), 2, 0xFF4F7DF3, 0xFFC4D7FF, true);
        stage.lookup("", 70, 105);
        stage.ui.open(new MapView(), 1);
        WorldMap map = WorldMap.get();
        for (int i = 0; i < 400 && (i < 3 || !map.drawn()); i++) {
            stage.frame(1);
            Worker.finish();
        }
        Layout.Mark mark = map.marks(-.625).stream().filter(one -> one.count() > 2 && one.count() <= 8).findFirst().orElseThrow();
        map.view.place(mark.spot().x(), mark.spot().z(), -.625);
        stage.frame(2);
        stage.point(100, 100);
        stage.point(224, 125);
        stage.frame(2.5f);
        assertTrue(map.hovered() instanceof Layout.Mark, String.valueOf(map.hovered()));
        List<String> shown = stage.ui.labels().stream().map(Paint.Label::text).toList();
        for (World.Spot spot : mark.spots()) assertTrue(shown.isEmpty() || shown.contains(spot.name()), spot.name() + " is not in " + shown);
        stage.click(224, 125);
        stage.frame(3);
        assertSame(mark.spots(), ((Layout.Mark) map.chosen()).spots());
        assertEquals("", stage.ui.focus(), "a click shows no ring");
        for (int i = 0; i < 3; i++) {
            stage.keys(Key.TAB);
            assertEquals("spot " + i, stage.ui.focus());
        }
        assertTrue(stage.ui.spoken()[0].startsWith(mark.spots().get(2).name()));
        stage.keys(Key.ENTER);
        assertSame(mark.spots().get(2), map.chosen());
        stage.frame(3.1f);
        assertEquals("button Close", stage.ui.focus());
        stage.keys(Key.ENTER);
        stage.frame(3.2f);
        assertEquals("query", stage.ui.focus());
        map.choose(null);
    }

    @Test
    void everyIconOfAGroupCanBePointedAt() throws Exception {
        Settings.MAP_LIST.write("shut,gathering");
        Preview.Stage stage = new Preview.Stage(Letters.own(), 2, 0xFF4F7DF3, 0xFFC4D7FF, true);
        stage.lookup("", 70, 105);
        stage.ui.open(new MapView(), 1);
        WorldMap map = WorldMap.get();
        for (int i = 0; i < 400 && (i < 3 || !map.drawn()); i++) {
            stage.frame(1);
            Worker.finish();
        }
        int[] seen = new int[3];
        for (double far : new double[] {-2.125, -.625}) for (Layout.Mark mark : map.marks(far)) {
            map.view.place(mark.spot().x(), mark.spot().z(), far);
            if (map.view.x() != mark.spot().x() || map.view.z() != mark.spot().z()) continue;
            int rear = mark.behind().size();
            double x = (stage.ui.pageWide() - 2) / 2.0, y = (stage.ui.pageHigh() - 3) / 2.0;
            Object whole = mark.count() > 1 ? mark : mark.spot();
            for (int at = 0; at <= rear; at++) {
                odyssey.ui.Thing thing = at == 0 ? map.world().thing(mark.spot()) : mark.behind().get(at - 1);
                double right = 5 * at - thing.wide / 2 + thing.wide + .5, up = -2 * at - thing.tall / 2 - .5;
                assertSame(whole, map.under(x + right, y - 2 * at), "the rightmost dot of icon " + at + " of " + mark);
                assertSame(whole, map.under(x + 5 * at, y + up), "the topmost dot of icon " + at + " of " + mark);
            }
            Object beyond = map.under(x + 5 * rear + 8.5, y - 2 * rear);
            assertTrue(beyond != whole, "and nothing beyond it");
            seen[rear]++;
        }
        for (int count : seen) assertTrue(count > 0, java.util.Arrays.toString(seen));
    }

    @Test
    void theNearestNameStandsWhereThereIsRoom() throws Exception {
        Settings.MAP_LIST.write("open,gathering");
        Preview.Stage stage = new Preview.Stage(Letters.own(), 2, 0xFF4F7DF3, 0xFFC4D7FF, true);
        stage.lookup("", 70, 105);
        WorldMap.begin(null, new WorldMap.Player() {
            @Override
            public boolean here() { return true; }
            @Override
            public double x() { return -500; }
            @Override
            public double z() { return -2300; }
            @Override
            public float yaw() { return 0; }
        });
        stage.ui.open(new MapView(), 1);
        WorldMap map = WorldMap.get();
        for (int i = 0; i < 400 && (i < 3 || !map.drawn()); i++) {
            stage.frame(1);
            Worker.finish();
        }
        stage.hover("layer " + World.Layer.QUESTS.label);
        for (int i = 0; i < 200 && map.near == null; i++) {
            stage.frame(2);
            Worker.finish();
        }
        World.Spot near = map.near;
        assertNotNull(near);
        assertEquals(World.Layer.QUESTS, near.layer());
        double scale = Math.pow(2, -.625);
        for (int at : new int[] {60, 260, 60, 436}) {
            map.view.place(near.x() + (223 - at) / scale, near.z(), -.625);
            stage.frame(3);
            stage.frame(3.1f);
            assertSame(near, map.near);
            assertEquals(at == 260, map.aside, "with the mark at " + at);
        }
        Settings.MAP_LIST.write(Settings.MAP_LIST.fallback);
    }
}
