package odyssey;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import odyssey.map.MapView;
import odyssey.map.Worker;
import odyssey.map.World.Layer;
import odyssey.map.WorldMap;
import odyssey.preview.Preview;
import odyssey.settings.Settings;
import odyssey.ui.Audit;
import odyssey.ui.Key;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class MapListTest {
    private Preview.Stage stage;

    @BeforeEach
    void open() {
        Settings.MAP_LIST.write("shut,gathering");
        stage = new Preview.Stage(Screen.letters(), 2, Screen.MAIN, Screen.ACCENT, true);
        stage.lookup("", 70, 105);
        again();
    }

    @AfterEach
    void reset() { Settings.MAP_LIST.write(Settings.MAP_LIST.fallback); }

    private void again() {
        stage.ui.open(new MapView(), 1);
        for (int i = 0; i < 200 && (i < 3 || !WorldMap.get().drawn()); i++) {
            stage.frame(1);
            Worker.finish();
        }
    }

    private void focus(String key) {
        for (int i = 0; i < 60 && !stage.ui.focus().equals(key); i++) stage.keys(Key.TAB);
        assertEquals(key, stage.ui.focus());
    }

    private void press(String key) {
        focus(key);
        stage.keys(Key.ENTER);
    }

    @Test
    void theListOpensSwitchesAndRemembers() {
        assertFalse(WorldMap.get().shows(Layer.GATHERING));
        press("layers");
        press("layer Caves");
        press("layer Guilds");
        assertFalse(WorldMap.get().shows(Layer.CAVES));
        assertFalse(WorldMap.get().lands());
        assertEquals("open,guilds,caves,gathering", Settings.MAP_LIST.get());
        for (Layer layer : Layer.values()) if (!WorldMap.get().shows(layer)) WorldMap.get().show(layer, true);
        WorldMap.get().lands(true);
        again();
        assertFalse(WorldMap.get().shows(Layer.CAVES), "the next opening looks as it was left");
        assertFalse(WorldMap.get().lands());
        assertTrue(WorldMap.get().shows(Layer.QUESTS));
        press("layer Caves");
        assertTrue(WorldMap.get().shows(Layer.CAVES));
    }

    @Test
    void aRowIsOnlyPointedAtWhileThePointerIsOnIt() {
        press("layers");
        stage.hover("layer " + Layer.DUNGEONS.label);
        stage.frame(2);
        assertEquals(Layer.DUNGEONS, WorldMap.get().pointed());
        stage.point(200, 150);
        stage.frame(3);
        assertNull(WorldMap.get().pointed());
    }

    @Test
    void theNumbersAreThereInTheFirstFrame() {
        Settings.MAP_LIST.write("open");
        again();
        stage.frame(2);
        int all = 0;
        for (Layer layer : Layer.values()) all += WorldMap.get().count(layer);
        assertTrue(all > 10);
        for (Layer layer : new Layer[] {Layer.RAIDS, Layer.DUNGEONS, Layer.TOWN}) {
            focus("layer " + layer.label);
            assertTrue(String.join(" ", stage.ui.spoken()).contains("on, " + WorldMap.get().count(layer) + " in view"), String.join(" ", stage.ui.spoken()));
        }
    }

    @Test
    void theResultsFitTheWindowInBothDirections() {
        stage.ui.frame(2, 1344, 844, 2, true, false);
        stage.ui.type("a");
        for (int[] size : new int[][] {{1344, 844, 15}, {960, 540, 6}, {1344, 844, 15}}) {
            stage.ui.frame(3, size[0], size[1], 2, true, false);
            assertEquals(size[2], results(), size[0] + " by " + size[1]);
            assertEquals(List.of(), new Audit(stage.ui, () -> {}).look());
        }
        for (int i = 0; i < 20; i++) stage.ui.key(Key.DOWN, false, false);
        stage.ui.frame(4, 960, 540, 2, true, false);
        stage.ui.key(Key.ENTER, false, false);
        assertNotNull(WorldMap.get().chosen(), "Enter opens the last result that still fits");
    }

    private int results() {
        int n = 0;
        while (true) try {
            stage.ui.aim("result " + n);
            n++;
        } catch (IllegalArgumentException none) {
            return n;
        }
    }

    @Test
    void whatWasPointedAtIsForgottenWhenTheMapCloses() {
        press("layers");
        WorldMap map = WorldMap.get();
        for (boolean waits : new boolean[] {true, false}) {
            stage.hover("layer " + Layer.DUNGEONS.label);
            stage.frame(2);
            assertEquals(Layer.DUNGEONS, map.pointed());
            stage.ui.close(2);
            if (waits) {
                stage.frame(2.02f);
                assertNull(map.pointed(), "already while it closes");
                stage.ui.point(300, 300);
                again();
                assertNull(map.pointed());
                assertTrue(map.shows(Layer.QUESTS));
            } else {
                map.tick(stage.ui);
                assertNull(map.pointed(), "and never on a card in Lookup, which draws the same map");
            }
        }
    }

    @Test
    void theSettingIsKeptButNeverShown() {
        assertTrue(Settings.all().stream().noneMatch(setting -> setting == Settings.MAP_LIST));
        assertEquals(Settings.MAP_LIST, Settings.find("map.list"));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () -> Settings.MAP_LIST.write("open;rm"));
    }
}
