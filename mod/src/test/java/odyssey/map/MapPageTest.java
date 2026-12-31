package odyssey.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import odyssey.Screen;
import odyssey.map.World.Land;
import odyssey.map.World.Layer;
import odyssey.preview.Invented;
import odyssey.preview.Preview;
import odyssey.preview.Scratch;
import odyssey.settings.Settings;
import odyssey.ui.Audit;
import odyssey.ui.Key;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class MapPageTest {
    private Preview.Stage stage;
    private WorldMap map;
    private float now = 1;

    @BeforeEach
    void open() throws IOException {
        Settings.MAP_LIST.write("shut,gathering");
        stage = new Preview.Stage(Screen.letters(), 2, 0xFF4F7DF3, 0xFFC4D7FF, true);
        stage.lookup("", 70, 105);
        WorldMap.owned(Invented.owners());
        again();
    }

    @AfterEach
    void reset() {
        Settings.MAP_LIST.write(Settings.MAP_LIST.fallback);
        WorldMap.owned(Owners.NONE);
    }

    private void again() {
        stage.ui.open(new MapView(), now);
        map = WorldMap.get();
        settle();
    }

    private void settle() {
        for (int i = 0; i < 400 && (i < 3 || !map.drawn()); i++) {
            stage.frame(now += .01f);
            Worker.finish();
        }
        assertTrue(map.drawn());
        assertEquals(List.of(), new Audit(stage.ui, () -> {}).look());
    }

    private void press(String key) {
        for (int i = 0; i < 80 && !stage.ui.focus().equals(key); i++) stage.keys(Key.TAB);
        assertEquals(key, stage.ui.focus());
        stage.keys(Key.ENTER);
        settle();
    }

    private void click(double worldX, double worldZ) {
        double x = (worldX - map.view.worldX(0)) * map.view.scale() + 4, z = (worldZ - map.view.worldZ(0)) * map.view.scale() + 4;
        stage.ui.point(x * stage.ui.dot(), z * stage.ui.dot());
        stage.frame(now += .5f);
        stage.ui.press();
        stage.ui.release();
        settle();
    }

    @Test
    void theLayersSwitchCountAndRemember() {
        press("layers");
        press("layer Caves");
        press("layer Guilds");
        press("button Treasury");
        assertEquals("open,guilds,caves,gathering,bytreasury", Settings.MAP_LIST.get());
        for (Layer layer : Layer.values()) map.show(layer, true);
        map.tint(WorldMap.Tint.GUILD);
        again();
        assertFalse(map.shows(Layer.CAVES) || map.shows(Layer.GUILDS), "the next opening looks as it was left");
        assertEquals(WorldMap.Tint.TREASURY, map.tint());
        assertTrue(map.shows(Layer.QUESTS) && map.count(Layer.QUESTS) > 0);
        stage.hover("layer Quests");
        stage.frame(now += .5f);
        assertTrue(String.join(" ", stage.ui.spoken()).contains(map.count(Layer.QUESTS) + " in view"), String.join(" ", stage.ui.spoken()));
        assertEquals(Layer.QUESTS, map.pointed());
        stage.point(200, 150);
        stage.frame(now += .5f);
        assertNull(map.pointed(), "a row is only pointed at while the pointer is on it");
    }

    @Test
    void aClickOnATerritoryTellsAllAndItsNeighboursLeadOn() {
        Land land = map.world().lands.stream().filter(one -> map.owners().owner(one.name()) != null && !one.links().isEmpty()).findFirst().orElseThrow();
        map.show(Layer.TOWN, false);
        for (Layer layer : Layer.values()) map.show(layer, layer == Layer.GUILDS);
        map.view.place(land.x(), land.z(), -.625);
        settle();
        click(land.x(), land.z());
        assertSame(land, map.chosen());
        String next = land.links().getFirst();
        press("land " + next);
        assertEquals(next, ((Land) map.chosen()).name());
        press("button Pin");
        assertEquals(next, Pins.all().getFirst().name());
        Pins.all().forEach(Pins::remove);
    }

    @Test
    void theGuildsStandInOrderAndSearchFindsThemToo() {
        press("guilds");
        press("guild OAK");
        assertEquals("OAK", ((Owners.Guild) map.chosen()).prefix());
        int mine = 0;
        for (Land land : map.world().lands) if (map.owners().owner(land.name()) == map.chosen()) {
            double x = (land.x() - map.view.worldX(0)) * map.view.scale(), z = (land.z() - map.view.worldZ(0)) * map.view.scale();
            assertTrue(x > 0 && z > 34 && x < stage.ui.wide() && z < stage.ui.high(), land.name() + " is framed");
            mine++;
        }
        assertEquals(mine, map.owners().count((Owners.Guild) map.chosen()));
        stage.ui.focusNext("query");
        settle();
        stage.ui.type("tide");
        stage.keys(Key.ENTER);
        assertEquals("Tide", ((Owners.Guild) map.chosen()).prefix());
        settle();
        assertEquals("button Close", stage.ui.focus(), "the keyboard goes on in the card");
        stage.ui.focusNext("query");
        settle();
        stage.ui.type("amber 1");
        stage.keys(Key.DOWN, Key.UP, Key.ENTER);
        assertTrue(map.chosen() instanceof Land land && land.name().startsWith("Amber 1"), String.valueOf(map.chosen()));
    }

    @Test
    void aGroupNamesAllItsPlacesAndEveryIconOfItCanBePointedAt() {
        map.show(Layer.GUILDS, false);
        settle();
        int seen = 0;
        for (Layout.Mark mark : map.sketch().layout.marks.get(Layout.band(-.625))) {
            if (mark.count() < 2 || mark.count() > 8) continue;
            map.view.place(mark.x(), mark.z(), -.625);
            double x = (mark.x() - map.view.worldX(0)) * map.view.scale(), z = (mark.z() - map.view.worldZ(0)) * map.view.scale();
            for (int rear = 0; rear <= mark.behind().size(); rear++) assertSame(mark, map.under(x + 5 * rear + 5, z - 2 * rear - 5), rear + " of " + mark);
            assertTrue(map.under(x + 5 * mark.behind().size() + 9, z) != mark);
            seen++;
        }
        assertTrue(seen > 5);
        Layout.Mark mark = map.sketch().layout.marks.get(Layout.band(-.625)).stream().filter(one -> one.count() > 2 && one.count() <= 8).findFirst().orElseThrow();
        map.view.place(mark.x(), mark.z(), -.625);
        click(mark.x(), mark.z());
        assertSame(mark, map.chosen());
        press("spot 2");
        assertSame(mark.spots().get(2), map.chosen());
        assertTrue(stage.ui.view().escape());
        assertNull(map.chosen());
        settle();
        map.view.show(-600, -2300, -.625, now);
        settle();
        map.view.update(now + 9, false);
        assertEquals(-600, map.view.x(), 1e-6, "without a card the middle of the page is the middle again");
    }

    @Test
    void asManyResultsAsFitAndEnterOpensOneOfThem() {
        for (int[] size : new int[][] {{1344, 844}, {960, 540}, {900, 512}}) {
            stage.ui.frame(now += .1f, size[0], size[1], 2, true, false);
            stage.ui.focusNext("query");
            stage.ui.invalidate();
            stage.ui.frame(now += .1f, size[0], size[1], 2, true, false);
            stage.ui.type("a");
            stage.ui.frame(now += .1f, size[0], size[1], 2, true, false);
            assertEquals(List.of(), new Audit(stage.ui, () -> {}).look(), size[0] + " by " + size[1]);
            for (int i = 0; i < 40; i++) stage.ui.key(Key.DOWN, false, false);
            stage.ui.key(Key.ENTER, false, false);
            assertTrue(map.chosen() != null);
            map.choose(null);
        }
    }

    @Test
    void newOwnersAreDrawnAndOnlyTheTimeMovesTheClock() {
        Owners before = map.owners();
        Sketch drawn = map.sketch();
        Owners later = new Owners(before.guilds(), before.holds().entrySet().stream().collect(java.util.stream.Collectors.toMap(java.util.Map.Entry::getKey, one -> {
            Owners.Hold hold = one.getValue();
            return new Owners.Hold(hold.guild(), hold.since(), hold.hq(), hold.treasury(), hold.defences(), hold.production(), hold.base(), List.of(9, 9, 9, 9, 9), hold.limit());
        })));
        WorldMap.owned(later);
        assertTrue(map.tick(stage.ui), "the page is drawn again");
        settle();
        assertSame(later, map.owners());
        assertSame(drawn, map.sketch(), "but not the map, because only what is stored changed");
        WorldMap.owned(Owners.NONE);
        settle();
        assertTrue(map.sketch() != drawn && map.sketch().areas.fills.isEmpty());
        for (int i = 0; i < 3; i++) map.tick(stage.ui);
        assertFalse(map.tick(stage.ui), "and then it rests");
    }

    @Test
    void pinsAreSavedAndDrawn() throws IOException {
        Path file = Scratch.folder().resolve("pins.json");
        Pins.start(file, problem -> { throw new AssertionError(problem); });
        Pins.Pin pin = new Pins.Pin("Old Mill", 1, 2, 3, -1);
        int before = map.chart.count();
        Pins.add(pin);
        Pins.add(pin);
        assertTrue(map.tick(stage.ui) && map.chart.count() > before);
        Worker.finish();
        assertEquals(List.of(pin), Pins.all());
        assertTrue(Files.readString(file).contains("Old Mill"));
        Files.writeString(file, "[]");
        Pins.refresh();
        Worker.finish();
        assertEquals(List.of(), Pins.all(), "another game took it away");
    }
}
