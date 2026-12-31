package odyssey;

import static org.junit.jupiter.api.Assertions.*;

import com.sun.management.ThreadMXBean;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import odyssey.lookup.Card;
import odyssey.lookup.Catalogue;
import odyssey.lookup.Library;
import odyssey.lookup.Names;
import odyssey.lookup.Relations;
import odyssey.lookup.Results;
import odyssey.lookup.Search;
import odyssey.preview.Preview.Stage;
import odyssey.preview.Room;
import odyssey.settings.Settings;
import odyssey.sidebar.Bookmarks;
import odyssey.sidebar.Box;
import odyssey.sidebar.SidebarView;
import odyssey.ui.Key;
import odyssey.ui.Motion;
import odyssey.ui.Node;
import odyssey.ui.Quads;
import odyssey.ui.Type;
import odyssey.ui.Ui;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

final class SidebarTest {
    @AfterEach
    void defaults() {
        Settings.SIDEBAR.set(true);
        Settings.LIGHT.set(true);
        Settings.SIDE.set("Right");
        Settings.COLUMNS.set(Settings.COLUMNS.fallback);
        Settings.ROWS.set(Settings.ROWS.fallback);
        Results.typed("");
    }

    private static Stage stage(int scale, int wide, int high) { return new Stage(Screen.letters(), scale, Screen.MAIN, Screen.ACCENT, false, wide, high); }

    private static Stage open(String query) {
        Stage stage = stage(2, 480, 270).sidebar(query);
        stage.frame(2);
        return stage;
    }

    private static Map<Long, float[]> items(Stage stage, float now) {
        stage.frame(now);
        Quads q = stage.ui.quads;
        Map<Long, float[]> out = new HashMap<>();
        for (int i = 0; i < q.count(); i++) {
            if ((q.flags(i) & Quads.ITEM) != Quads.ITEM || !q.visible(i)) continue;
            int at = i * Quads.BYTES, curve = q.data().getInt(at + 20), move = q.data().getInt(at + 24), rate = q.data().getInt(at + 32);
            float t = Math.max(0, now - q.data().getFloat(at + 16)), d = (curve >>> 4 & 0xFFF) / 1000f, k = Motion.done(curve & 15, t, d);
            out.put(q.id(i), new float[] {q.left(i) + Motion.offset(curve & 15, t, d, (short) move / 8f, (short) rate),
                q.top(i) + Motion.offset(curve & 15, t, d, (move >> 16) / 8f, rate >> 16) + stage.ui.frame().getFloat(16) * q.factor(i), (curve >>> 16 & 255) * (1 - k) + (curve >>> 24) * k});
        }
        return out;
    }

    private static Catalogue usual;

    @AfterEach
    void usualItems() {
        if (usual != null) Library.show(usual);
        usual = null;
    }

    private static void many() {
        if (usual != null) return;
        stage(1, 480, 270).sidebar("");
        usual = Library.snapshot().catalogue();
        StringBuilder many = new StringBuilder("[");
        for (int i = 0; i < 4000; i++) many.append(i == 0 ? "" : ",").append("{\"displayName\":\"Lantern ").append(i).append(i % 2 == 0 ? " Odd" : " Even").append("\",\"type\":\"weapon\",\"subType\":\"bow\",\"tier\":\"mythic\",\"requirements\":{\"level\":").append(i % 100).append("}}");
        Library.show(Catalogue.parse(Map.of("items", many.append("]").toString().getBytes(StandardCharsets.UTF_8))));
    }

    private static Stage crowded(int scale, int wide, int high, Box... taken) {
        many();
        Stage stage = stage(scale, wide, high).sidebar("", room -> room.taken.addAll(List.of(taken)));
        stage.frame(2);
        return stage;
    }

    private static List<Box> icons(Stage stage, int scale) {
        return items(stage, stage.ui.now() + 1).values().stream().map(at -> new Box(Math.round(at[0] / scale), Math.round(at[1] / scale), 16, 16)).toList();
    }

    private static Box field(Stage stage) {
        stage.sidebar.find();
        stage.frame(stage.ui.now() + 1);
        return stage.sidebar.places().getLast();
    }

    @ParameterizedTest
    @CsvSource({"1,480,270", "3,640,360", "4,427,240", "2,1052,518", "5,512,288", "2,1280,720", "1,2560,1440"})
    void theListStandsAtTheWallAndFillsTheHeight(int scale, int wide, int high) {
        Stage stage = crowded(scale, wide, high);
        List<Box> all = icons(stage, scale);
        Box field = field(stage);
        assertEquals(wide - 5, all.stream().mapToInt(Box::right).max().orElseThrow(), "five dots from the wall, for the scroll bar");
        assertTrue(all.stream().mapToInt(Box::x).min().orElseThrow() >= stage.room.container.right() + 5);
        assertTrue(field.y() >= 0 && field.bottom() <= high && field.right() <= wide, "the field is whole: " + field);
        assertTrue(high - field.bottom() <= 5, "and at the bottom");
        int top = all.stream().mapToInt(Box::y).min().orElseThrow(), low = all.stream().mapToInt(Box::bottom).max().orElseThrow();
        assertTrue(top <= 14 && field.y() - low <= 14, "nothing is left empty: " + top + " above, " + (field.y() - low) + " below");
    }

    @ParameterizedTest
    @CsvSource({"2,1052,518,70", "2,1052,518,120", "5,512,288,36", "3,640,360,120", "2,480,270,120"})
    void whatIsInTheWayOnlyTakesItsCells(int scale, int wide, int high, int across) {
        Box c = crowded(scale, wide, high).room.container;
        Box[] effects = {new Box(c.right() + 2, c.y(), across, 32), new Box(c.right() + 2, c.y() + 33, across - 9, 32)};
        List<Box> free = icons(crowded(scale, wide, high), scale), shown = icons(crowded(scale, wide, high, effects), scale);
        assertEquals(field(crowded(scale, wide, high)), field(crowded(scale, wide, high, effects)), "the field stays where it is");
        for (Box icon : shown) assertTrue(free.contains(icon), "no cell moves: " + icon);
        for (Box icon : free) {
            Box cell = new Box(icon.x() - 1, icon.y() - 1, 18, 18);
            boolean covered = List.of(effects).stream().anyMatch(box -> cell.x() < box.right() && box.x() < cell.right() && cell.y() < box.bottom() && box.y() < cell.bottom());
            assertEquals(!covered, shown.contains(icon), "the cell at " + icon);
        }
    }

    @Test
    void theFieldStepsAboveWhatStandsInTheCorner() {
        Stage stage = crowded(2, 480, 270, new Box(440, 240, 40, 30));
        Box field = field(stage);
        assertTrue(field.bottom() <= 240 && field.y() > 200, "at " + field);
        for (Box icon : icons(stage, 2)) assertTrue(icon.bottom() <= field.y());
    }

    @Test
    void aCoveredCellBelongsToWhatCoversIt() {
        Stage stage = crowded(2, 480, 270, new Box(330, 52, 60, 32));
        stage.ui.point(345 * 2, 65 * 2);
        stage.frame(3);
        assertFalse(stage.sidebar.over());
        assertEquals(-1, stage.sidebar.under());
        assertFalse(stage.sidebar.press(false), "a click goes to the game");
        stage.ui.point(460 * 2, 65 * 2);
        stage.frame(4);
        assertTrue(stage.sidebar.over());
        assertTrue(stage.sidebar.under() >= 0);
    }

    @Test
    void withTooLittleRoomItFoldsAway() {
        many();
        Stage stage = stage(1, 320, 240).sidebar("", room -> room.container = new Box(20, 20, 280, 200));
        Box handle = new Box(313, 100, 7, 40);
        assertTrue(items(stage, 3).isEmpty());
        assertEquals(List.of(handle), stage.sidebar.places(), "only the handle is in the way");
        stage.ui.point(317, 120);
        assertTrue(items(stage, 4).size() > 40, "the handle slides it out");
        assertTrue(stage.sidebar.places().contains(new Box(204, 0, 116, 240)));
        stage.ui.point(10, 10);
        assertTrue(items(stage, 5).isEmpty(), "and it goes away again");
    }

    @Test
    void nothingGlidesWhateverHappens() {
        Stage stage = open("");
        stage.ui.point(700, 100);
        items(stage, 3);
        List<Runnable> all = List.of(() -> stage.ui.point(740, 140), () -> stage.ui.wheel(-1), () -> Results.typed("mythic"), () -> Results.typed(""), () -> stage.ui.point(10, 10));
        for (Runnable one : all) {
            one.run();
            float now = stage.ui.now() + .01f;
            Map<Long, float[]> first = items(stage, now), later = items(stage, now + 2);
            assertEquals(first.keySet(), later.keySet());
            for (var at : first.entrySet()) assertArrayEquals(later.get(at.getKey()), at.getValue(), .01f, "it is there in the same frame");
        }
    }

    @Test
    void scrollingGoesByRowsToTheVeryLastItem() {
        Stage stage = open("");
        int most = items(stage, 3).size();
        stage.ui.point(700, 100);
        stage.frame(3);
        int first = stage.sidebar.under();
        stage.ui.wheel(-1);
        stage.frame(4);
        assertNotEquals(first, stage.sidebar.under());
        stage.ui.wheel(1);
        stage.frame(5);
        assertEquals(first, stage.sidebar.under(), "back where it was");
        for (int i = 0; i < 400; i++) stage.ui.wheel(-1);
        int end = items(stage, 6).size();
        assertTrue(end > most - 8 && end <= most, end + " of " + most + " cells are full at the end");
    }

    @Test
    void anIdleSidebarAllocatesNothing() {
        Stage stage = open("bow");
        ThreadMXBean bean = (ThreadMXBean) ManagementFactory.getThreadMXBean();
        long before = 0;
        for (int i = 0; i < 40000; i++) {
            if (i == 30000) before = bean.getCurrentThreadAllocatedBytes();
            stage.frame(3 + i * .001f);
        }
        assertTrue(bean.getCurrentThreadAllocatedBytes() - before < 1000);
    }

    @Test
    void theNamesOnWynncraftItemsAreFound() {
        open("");
        assertEquals("Emberfall", Library.name("§5§lEmberfall\uE042\uDB3F\uDFFF"));
        assertEquals("Emberfall", Library.name("\uE012§6Unidentified Emberfall"));
        assertEquals("Emberfall", Library.name("§3⬡ Shiny Emberfall §7[96.4%]"));
        assertEquals("Emberfall", Library.name("ÀÀ§dEmberfall§rÀ"));
        assertEquals("Oak Plank", Library.name("§fOak Plank§6 [§e✫§8✫✫§6]"));
        assertEquals("Emberfall", Library.name("(Emberfall)"));
        assertEquals("Emberfallen Hero", Library.name("Emberfallen Hero"), "a name inside a longer word is another name");
        assertEquals(Names.UNKNOWN, Library.find("§aEmerald"));
        assertEquals(Names.UNKNOWN, Library.find(""));
    }

    @Test
    void aSearchDarkensTheRestOfTheChestAndADoubleClickTurnsThatOff() {
        Stage stage = open("");
        assertEquals(0, dark(stage, 3));
        stage.point(332 + 40 - 16, 254 - 11);
        stage.ui.press();
        stage.ui.release();
        stage.ui.type("bow");
        assertEquals(9, dark(stage, 4));
        stage.ui.press();
        stage.ui.release();
        stage.ui.press();
        stage.ui.release();
        assertFalse(Settings.LIGHT.get());
        assertEquals(0, dark(stage, 5));
        stage.keys(Key.ESCAPE);
        assertEquals("", Results.last());
        assertTrue(stage.ui.typing());
        stage.keys(Key.ESCAPE);
        assertFalse(stage.ui.typing());
        assertFalse(stage.closed);
    }

    private static int dark(Stage stage, float now) {
        stage.frame(now);
        Quads q = stage.ui.quads;
        int dark = 0;
        for (int i = 0; i < q.count(); i++) if ((q.flags(i) & 7) == Quads.BOX && q.visible(i) && q.width(i) == 32 && q.left(i) < 328 * 2 && q.left(i) >= 152 * 2 && q.color(i, 0) >>> 24 > 150) dark++;
        return dark;
    }

    @Test
    void leftOpensRightShowsUsesAndTheKeyboardFindsItsWay() {
        Stage stage = open("oak plank");
        int oak = Library.find("Oak Plank");
        stage.click(332 + 8 - 16, 15 - 11);
        stage.ui.press(true);
        stage.ui.release();
        assertEquals(List.of(oak, -oak), stage.room.opened);
        assertEquals(oak, stage.sidebar.under());
        assertTrue(stage.ui.over());
        stage.point(-10, 100);
        assertFalse(stage.ui.over(), "the rest of the screen is not ours");
        stage.click(332 + 40 - 16, 254 - 11);
        stage.keys(Key.DOWN, Key.ENTER);
        assertEquals(3, stage.room.opened.size());
    }

    @Test
    void bookmarksAreKeptMovedAndCounted(@TempDir Path folder) throws IOException {
        Stage stage = open("");
        for (String name : List.of("Ambersong", "Emberfall", "Boots 10-12")) stage.pin(name);
        stage.frame(3);
        assertEquals(24 + 3, stage.room.carried(Library.find("Oak Plank")) * 4 + stage.room.carried(Library.find("Iron Bar")));
        Path file = folder.resolve("bookmarks.txt");
        Files.write(file, List.of("WEAPON/Ambersong", "WEAPON/Gone", "ARMOUR/Emberfall"));
        Bookmarks pins = new Bookmarks(file, problem -> fail(problem));
        SidebarView view = new SidebarView(pins);
        stage.room = new Room(480, 270);
        view.enter(stage.room);
        stage.ui.open(view, 3);
        for (int i = 0; i < 200 && items(stage, 3 + i * .01f).keySet().size() < 106; i++) sleep();
        long left = items(stage, 6).values().stream().filter(at -> at[0] < 148 * 2).count();
        assertEquals(2, left);
        stage.ui.point(120 * 2, 60 * 2);
        stage.frame(6.1f);
        stage.ui.press();
        stage.ui.point(126 * 2, 61 * 2);
        stage.frame(6.1f);
        stage.ui.point(143 * 2, 62 * 2);
        stage.frame(6.2f);
        stage.ui.release();
        stage.frame(7);
        assertTrue(stage.room.opened.isEmpty(), "a drag opens nothing");
        pins.flush();
        assertEquals(List.of("ARMOUR/Emberfall", "WEAPON/Ambersong", "WEAPON/Gone"), Files.readAllLines(file));
    }

    private static void sleep() {
        try {
            Thread.sleep(5);
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        }
    }

    @Test
    void itSaysWhereItStandsAndNothingWhenItIsGone() {
        Stage stage = open("");
        for (String name : List.of("Ambersong", "Emberfall")) stage.pin(name);
        stage.frame(3);
        List<Box> places = stage.sidebar.places();
        assertEquals(4, places.size(), "the list, its field and two bookmarks");
        for (float[] at : items(stage, 5).values()) {
            float x = at[0] / 2, y = at[1] / 2;
            if (y >= 0 && y + 16 <= 270 - 17) assertTrue(places.stream().anyMatch(box -> box.x() <= x && x + 16 <= box.right() && box.y() <= y && y + 16 <= box.bottom()), "an item at " + x + ", " + y);
        }
        stage.ui.invalidate();
        stage.frame(6);
        assertEquals(places, stage.sidebar.places());
        Settings.SIDEBAR.set(false);
        stage.frame(7);
        assertEquals(List.of(), stage.sidebar.places());
    }

    @Test
    void hiddenMeansGone() {
        Stage stage = open("");
        Settings.SIDEBAR.set(false);
        assertTrue(items(stage, 3).isEmpty());
        stage.ui.invalidate();
        assertTrue(items(stage, 5).isEmpty());
        assertEquals(0, stage.ui.quads.layers());
        assertFalse(stage.ui.quads.crowded(), "an empty sidebar is no reason for the simple look");
        Settings.SIDEBAR.set(true);
        assertTrue(items(stage, 6).size() > 80);
    }

    @Test
    void theBookmarksStayBesideTheContainer() {
        Stage stage = open("");
        for (String name : List.of("Ambersong", "Boots 10-12", "Emberfall")) stage.pin(name);
        Box c = stage.room.container;
        List<Box> near = icons(stage, 2).stream().filter(icon -> icon.right() <= c.x()).toList();
        assertEquals(c.y(), near.stream().mapToInt(Box::y).min().orElseThrow());
        assertTrue(near.stream().mapToInt(Box::right).max().orElseThrow() <= c.x() - 5);
    }

    @Test
    void upAndDownGoThroughTheLastSearches() {
        Results.typed("bow");
        Results.keep();
        Results.typed("oak");
        Results.keep();
        Results.typed("bow");
        Results.keep();
        Stage stage = open("");
        stage.ui.focusNext("query");
        stage.ui.invalidate();
        stage.frame(3);
        stage.ui.type("ma");
        stage.keys(Key.UP);
        assertEquals("bow", Results.last(), "each only once, the latest first");
        stage.keys(Key.UP);
        assertEquals("oak", Results.last());
        assertTrue(stage.ui.typing());
        stage.keys(Key.DOWN, Key.DOWN);
        assertEquals("ma", Results.last(), "and back to what you were typing");
        stage.keys(Key.DOWN);
        assertEquals("ma", Results.last());
        stage.keys(Key.UP);
        stage.ui.type("s");
        stage.keys(Key.DOWN);
        assertEquals("bows", Results.last(), "typing starts anew");
    }

    @Test
    void aSearchFromLookupStartsTheLastSearchesAnew() {
        for (String one : List.of("oak", "bow")) {
            Results.typed(one);
            Results.keep();
        }
        Stage stage = open("");
        stage.ui.focusNext("query");
        stage.ui.invalidate();
        stage.frame(3);
        stage.keys(Key.UP, Key.UP);
        assertEquals("oak", Results.last());
        Results.typed("ember");
        stage.ui.invalidate();
        stage.frame(4);
        stage.keys(Key.UP);
        assertEquals("bow", Results.last());
        stage.keys(Key.DOWN);
        assertEquals("ember", Results.last(), "what came from Lookup is not lost");
    }

    @Test
    void aRightClickOnTheFieldClearsItAndUpBringsItBack() {
        Stage stage = open("oak plank");
        Box field = field(stage);
        stage.ui.point(field.x() * 2 + 60, field.y() * 2 + 16);
        stage.frame(stage.ui.now() + 1);
        stage.sidebar.press(true);
        stage.ui.release();
        stage.frame(stage.ui.now() + 1);
        assertEquals("", Results.last());
        stage.ui.focusNext("query");
        stage.ui.invalidate();
        stage.frame(stage.ui.now() + 1);
        stage.keys(Key.UP);
        assertEquals("oak plank", Results.last());
    }

    @Test
    void theChosenFieldShowsAnExampleThatFitsAndWorks() {
        for (int[] size : new int[][] {{1, 1280, 720}, {2, 480, 270}, {4, 427, 240}, {4, 360, 240}}) {
            Stage stage = stage(size[0], size[1], size[2]).sidebar("");
            stage.frame(2);
            assertFalse(shown(stage, size).contains("lvl>90"), "only when it's chosen");
            stage.sidebar.find();
            stage.frame(3);
            stage.frame(4);
            assertTrue(shown(stage, size).contains("lvl>90"), size[1] + ": " + shown(stage, size));
            stage.ui.type("b");
            stage.frame(5);
            assertFalse(shown(stage, size).contains("lvl>90"));
            stage.sidebar.leave();
        }
    }

    private static String shown(Stage stage, int[] size) {
        stage.ui.invalidate();
        stage.ui.frame(stage.ui.now() + 1, size[0] * size[1], size[0] * size[2], size[0], true, true);
        return stage.ui.labels().stream().map(odyssey.ui.Paint.Label::text).collect(java.util.stream.Collectors.joining("|"));
    }

    @Test
    void theKeyboardGetsOutOfTheListForwardsBackwardsAndToTheChest() {
        Stage stage = open("");
        for (String name : List.of("Ambersong", "Emberfall")) stage.pin(name);
        stage.ui.focusNext("grid");
        stage.ui.invalidate();
        stage.frame(3);
        List<String> forwards = new ArrayList<>(), backwards = new ArrayList<>();
        for (boolean back : new boolean[] {false, true}) for (int i = 0; i < 4; i++) {
            stage.ui.key(Key.TAB, back, false);
            stage.frame(stage.ui.now() + 1);
            (back ? backwards : forwards).add(stage.ui.focus());
        }
        assertEquals(Set.of("query", "pin WEAPON/Ambersong", "pin ARMOUR/Emberfall", "grid"), Set.copyOf(forwards));
        assertEquals("grid", forwards.getLast(), "once around");
        assertEquals("grid", backwards.getLast());
        assertEquals(forwards.subList(0, 3).reversed(), backwards.subList(0, 3));
        for (String from : List.of("grid", "pin WEAPON/Ambersong", "query")) {
            stage.ui.focusNext(from);
            stage.ui.invalidate();
            stage.frame(stage.ui.now() + 1);
            assertEquals(from, stage.ui.focus());
            stage.keys(Key.ESCAPE);
            assertEquals("", stage.ui.focus(), "from " + from + " back to the chest");
        }
    }

    @Test
    void enterCopiesAResultAndStillOpensWhatASearchFinds() {
        Stage stage = open("");
        int[] size = {2, 480, 270};
        stage.sidebar.find();
        stage.frame(3);
        stage.ui.type("45*64+12");
        assertTrue(shown(stage, size).contains("2,892") && shown(stage, size).contains("Enter copies it"));
        assertFalse(stage.sidebar.lights(), "the chest stays as it is");
        stage.keys(Key.ENTER);
        assertEquals("2892", stage.room.copied);
        assertTrue(stage.room.opened.isEmpty());
        assertTrue(shown(stage, size).contains("Copied") && !shown(stage, size).contains("Enter copies it"));
        stage.keys(Key.ESCAPE);
        stage.room.copied = "";
        stage.ui.type("oak plank");
        assertFalse(shown(stage, size).contains("copies"));
        stage.keys(Key.ENTER);
        assertEquals("", stage.room.copied);
        assertEquals(List.of(Library.find("Oak Plank")), stage.room.opened);
    }

    @Test
    void theResultNeverCoversTheChestAndTakesItsClicks() {
        for (String side : List.of("Right", "Left")) for (int[] size : new int[][] {{1, 320, 180}, {1, 330, 240}, {2, 427, 240}, {2, 480, 270}}) {
            Settings.SIDE.set(side);
            Stage stage = stage(size[0], size[1], size[2]).sidebar("1234567e");
            stage.frame(2);
            stage.sidebar.find();
            stage.frame(3);
            Box result = stage.sidebar.places().stream().filter(place -> place.h() > 50 && place.w() < 200).findFirst().orElseThrow(), c = stage.room.container;
            assertTrue(result.right() <= c.x() || result.x() >= c.right(), side + " at " + size[1] + ": " + result + " over " + c);
            assertTrue(result.x() >= 0 && result.right() <= size[1]);
            String all = shown(stage, size);
            assertTrue(!all.contains("…") && all.contains("19,290 eb") && all.contains("26 eb") && all.contains("copies"), all);
            stage.ui.point((result.x() + 5) * size[0], (result.y() + 5) * size[0]);
            assertTrue(stage.sidebar.press(false), "the click stays here");
            stage.ui.release();
        }
    }

    @Test
    void aLongNumberIsNeverCutOff() {
        int[] size = {1, 320, 180};
        for (String side : List.of("Right", "Left")) for (String[] sum : new String[][] {{"123456789*1", "123,456,789"}, {"-999999999999*1", "-999,999,999,999"}, {"1/3", "0.3333"}}) {
            Settings.SIDE.set(side);
            Stage stage = stage(size[0], size[1], size[2]).sidebar(sum[0]);
            stage.frame(2);
            stage.sidebar.find();
            stage.frame(3);
            String all = shown(stage, size);
            assertTrue(all.replace("|", "").contains(sum[1]) && !all.contains("…"), all);
        }
    }

    @Test
    void anAmountBeforeARecipeShowsWhatItNeeds() {
        int[] size = {2, 480, 270};
        Stage stage = open("");
        stage.sidebar.find();
        stage.frame(3);
        stage.ui.type("16x boots 10-12");
        int recipe = Library.find("Boots 10-12");
        String all = shown(stage, size);
        assertTrue(all.contains("16 × Boots 10-12"), all);
        assertTrue(stage.sidebar.counts(), "what you carry is read");
        Catalogue data = Library.snapshot().catalogue();
        for (String need : data.details(recipe).needs()) {
            if (!need.matches("\\d+ × .*")) continue;
            int each = Integer.parseInt(need.split(" ")[0]);
            String name = need.substring(need.indexOf("× ") + 2);
            assertTrue(all.contains(" of " + String.format(java.util.Locale.ROOT, "%,d", each * 16)), need + " in " + all);
        }
        stage.keys(Key.ENTER);
        assertEquals(List.of(recipe), stage.room.opened, "Enter still opens it");
        assertEquals("", stage.room.copied);
    }

    @Test
    void anAmountWithoutARecipeIsASearch() {
        int[] size = {2, 480, 270};
        Stage plain = open("oak plank"), many = open("64x oak plank");
        assertEquals(icons(plain, 2).size(), icons(many, 2).size());
        assertFalse(shown(many, size).contains(" of "));
        assertTrue(icons(open("64x"), 2).size() > 40, "every item until a name follows");
        assertTrue(shown(open("3stx 12"), size).isEmpty() || !shown(open("3stx 12"), size).contains("Nothing"), "still typing");
        assertTrue(shown(open("zzzzq"), size).contains("Nothing found"));
    }

    @Test
    void theItemsMakeRoomForWhatARecipeNeeds() {
        for (int[] size : new int[][] {{2, 480, 270}, {2, 427, 240}, {1, 320, 240}}) {
            Stage stage = stage(size[0], size[1], size[2]).sidebar("16x boots");
            stage.frame(2);
            stage.sidebar.find();
            stage.frame(3);
            Box panel = stage.sidebar.places().getLast(), c = stage.room.container;
            assertTrue(panel.h() > 50 && (panel.right() <= c.x() || panel.x() >= c.right()), panel + " beside " + c);
            List<Box> in = icons(stage, size[0]).stream().filter(icon -> icon.x() < panel.right() && panel.x() < icon.right() && icon.y() < panel.bottom() && panel.y() < icon.bottom()).toList();
            assertEquals(2, in.size(), "only its two materials stand in it: " + in);
        }
    }

    private static void recipes(int many, int materials, String longest) {
        if (usual != null) return;
        stage(1, 480, 270).sidebar("");
        usual = Library.snapshot().catalogue();
        StringBuilder items = new StringBuilder("["), recipes = new StringBuilder("[");
        for (int i = 0; i < materials; i++) items.append(i == 0 ? "" : ",").append("{\"displayName\":\"Moss ").append((char) ('A' + i)).append("\",\"internalName\":\"Moss ").append((char) ('A' + i)).append("\",\"type\":\"material\"}");
        items.append(",{\"displayName\":\"").append(longest).append("\",\"internalName\":\"").append(longest).append("\",\"type\":\"material\"}]");
        for (int i = 0; i < many; i++) {
            recipes.append(i == 0 ? "" : ",").append("{\"type\":\"boots\",\"skill\":\"tailoring\",\"level\":{\"minimum\":").append(i * 2 + 1).append(",\"maximum\":").append(i * 2 + 2).append("},\"materials\":[");
            for (int k = 0; k < 1 + i % materials; k++) recipes.append(k == 0 ? "" : ",").append("{\"item\":\"").append(i % 5 == 3 && k == 0 ? longest : "Moss " + (char) ('A' + k)).append("\",\"amount\":").append(k + 2).append("}");
            recipes.append("]}");
        }
        Library.show(Catalogue.parse(Map.of("items", items.toString().getBytes(StandardCharsets.UTF_8), "recipes", recipes.append("]").toString().getBytes(StandardCharsets.UTF_8))));
    }

    @ParameterizedTest
    @CsvSource({"3,2,480,270", "12,2,480,270", "4,2,427,240", "3,1,320,240", "12,1,1280,720"})
    void pointingAtAnyRecipeMovesNothingAndCoversNothing(int columns, int scale, int wide, int high) {
        recipes(24, 8, "Extraordinarily Long Winterbloom Moss Fibre");
        Settings.COLUMNS.set(columns);
        Stage stage = stage(scale, wide, high).sidebar("64x boots");
        stage.frame(2);
        stage.sidebar.find();
        stage.frame(3);
        Box panel = stage.sidebar.places().getLast();
        assertTrue(panel.h() > 30 && panel.y() >= 0, "a panel at " + panel);
        List<Box> cells = icons(stage, scale).stream().filter(icon -> !meet(icon, panel)).sorted(java.util.Comparator.comparing(Box::y).thenComparing(Box::x)).toList();
        assertTrue(cells.size() >= 3, cells.size() + " recipes to point at");
        Set<Integer> pointed = new HashSet<>();
        for (Box cell : cells) {
            stage.ui.point((cell.x() + 8) * scale, (cell.y() + 8) * scale);
            stage.frame(stage.ui.now() + 1);
            assertTrue(stage.sidebar.under() >= 0, "at " + cell);
            pointed.add(stage.sidebar.under());
            assertEquals(panel, stage.sidebar.places().getLast(), "one size for all");
            List<Box> now = icons(stage, scale).stream().filter(icon -> !meet(icon, panel)).sorted(java.util.Comparator.comparing(Box::y).thenComparing(Box::x)).toList();
            assertEquals(cells, now, "nothing moves");
            assertTrue(icons(stage, scale).stream().filter(icon -> meet(icon, panel)).allMatch(icon -> icon.x() == panel.x() + (panel.w() < 80 ? 4 : 8)), "only materials stand in the panel");
            String all = shown(stage, new int[] {scale, wide, high});
            assertTrue(all.contains("of ") || all.contains("more"), all);
        }
        assertEquals(cells.size(), pointed.size());
    }

    private static boolean meet(Box a, Box b) { return a.x() < b.right() && b.x() < a.right() && a.y() < b.bottom() && b.y() < a.bottom(); }

    @Test
    void aLargeTotalIsNeverCutOff() {
        for (int[] size : new int[][] {{1, 320, 240}, {2, 427, 240}, {2, 480, 270}}) {
            Stage stage = stage(size[0], size[1], size[2]).sidebar("9999x boots 10-12");
            stage.frame(2);
            stage.sidebar.find();
            stage.frame(3);
            String all = shown(stage, size);
            Catalogue data = Library.snapshot().catalogue();
            int hidden = all.contains("and 1 more") ? 1 : 0, whole = 0, needs = 0;
            for (String need : data.details(Library.find("Boots 10-12")).needs()) if (need.matches("\\d+ × .*")) {
                needs++;
                if (all.replaceAll("[| ]", "").contains(String.format(java.util.Locale.ROOT, "of%,d", Integer.parseInt(need.split(" ")[0]) * 9999L))) whole++;
            }
            assertEquals(needs - hidden, whole, all);
            assertTrue(hidden == 0 || size[1] == 320, all);
            assertFalse(all.contains("…"), all);
        }
    }

    @Test
    void aFullInventoryDoesNotCutOffTheTotal() {
        for (int[] size : new int[][] {{1, 320, 240}, {1, 360, 240}, {2, 427, 240}, {2, 480, 270}}) {
            Stage stage = stage(size[0], size[1], size[2]).sidebar("1x boots 10-12", room -> {
                java.util.Arrays.fill(room.names, "Oak Plank");
                room.each = 2304 / room.names.length;
            });
            stage.frame(2);
            stage.sidebar.find();
            stage.frame(3);
            String all = shown(stage, size);
            assertTrue(all.contains("2,304") && !all.contains("…"), size[1] + ": " + all);
        }
    }

    @Test
    void whatARecipeNeedsCoversNoEffectAndNoButton() {
        for (Box taken : List.of(new Box(333, 210, 24, 20), new Box(330, 52, 120, 65), new Box(330, 52, 120, 140), new Box(400, 200, 60, 20))) {
            Stage stage = stage(2, 480, 270).sidebar("16x boots", room -> room.taken.add(taken));
            stage.frame(2);
            stage.sidebar.find();
            stage.frame(3);
            Box last = stage.sidebar.places().getLast();
            assertTrue(last.h() == 19 || !meet(last, taken), last + " over " + taken);
            for (Box icon : icons(stage, 2)) assertFalse(meet(icon, taken), icon + " over " + taken);
        }
    }

    @Test
    void moreThanSixMaterialsEndWithHowManyAreLeft() {
        recipes(8, 8, "Moss Z");
        Stage stage = stage(1, 1280, 720).sidebar("2x boots 15-16");
        stage.frame(2);
        assertTrue(shown(stage, new int[] {1, 1280, 720}).contains("and 2 more"), shown(stage, new int[] {1, 1280, 720}));
    }

    @Test
    void theLineAboutEnterIsOnlyThereWhenEnterCopies() {
        Stage stage = open("45*64+12");
        int[] size = {2, 480, 270};
        assertTrue(shown(stage, size).contains("2,892"));
        assertFalse(shown(stage, size).contains("copies"), "the field isn't chosen");
        stage.sidebar.find();
        stage.frame(stage.ui.now() + 1);
        assertTrue(shown(stage, size).contains("Enter copies it"));
        for (int i = 0; i < 3; i++) {
            stage.keys(Key.TAB);
            assertEquals("query", stage.ui.focus(), "there is no list to go to");
        }
        stage.keys(Key.ESCAPE, Key.ESCAPE, Key.ENTER);
        assertEquals("", stage.room.copied);
    }

    @Test
    void afterTabEveryArrowMovesThroughTheList() {
        Stage stage = open("");
        stage.ui.focusNext("query");
        stage.ui.invalidate();
        stage.frame(3);
        stage.keys(Key.TAB);
        assertEquals("grid", stage.ui.focus());
        int first = stage.sidebar.chosen();
        stage.keys(Key.DOWN);
        int below = stage.sidebar.chosen();
        stage.keys(Key.RIGHT);
        int beside = stage.sidebar.chosen();
        assertEquals(3, Set.of(first, below, beside).size());
        stage.keys(Key.LEFT);
        assertEquals(below, stage.sidebar.chosen());
        stage.keys(Key.UP);
        assertEquals(first, stage.sidebar.chosen());
        assertEquals("", Results.last(), "without changing the search");
    }

    @Test
    void theListAndTheBookmarksChangeSides() {
        Stage stage = crowded(2, 480, 270);
        for (String name : List.of("Lantern 7 Even", "Lantern 8 Odd")) stage.pin(name);
        Box c = stage.room.container;
        List<Box> before = icons(stage, 2);
        int many = (int) before.stream().filter(icon -> icon.x() >= c.right()).count();
        assertEquals(2, before.size() - many);
        Settings.SIDE.set("Left");
        List<Box> after = icons(stage, 2);
        List<Box> pins = after.stream().filter(icon -> icon.x() >= c.right()).toList(), list = after.stream().filter(icon -> icon.right() <= c.x()).toList();
        assertEquals(2, pins.size());
        assertTrue(pins.stream().allMatch(icon -> icon.x() < c.right() + 45), "beside the container: " + pins);
        assertEquals(many, list.size());
        assertEquals(5, list.stream().mapToInt(Box::x).min().orElseThrow(), "at the wall");
        Box field = stage.sidebar.places().stream().filter(place -> place.h() == 19).findFirst().orElseThrow();
        assertTrue(field.x() >= 0 && field.right() <= c.x() && field.bottom() <= 270, "at " + field);
        assertTrue(stage.sidebar.places().stream().allMatch(place -> place.x() >= 0 && (place.right() <= c.x() || place.x() >= c.right())), stage.sidebar.places().toString());
        stage.point(12, 60);
        stage.frame(stage.ui.now() + 1);
        assertTrue(stage.sidebar.under() >= 0);
        int first = stage.sidebar.under();
        stage.ui.wheel(-1);
        stage.frame(stage.ui.now() + 1);
        assertNotEquals(first, stage.sidebar.under());
    }

    @Test
    void onTheLeftWhatIsInTheWayOnlyTakesItsCellsToo() {
        Settings.SIDE.set("Left");
        Box taken = new Box(90, 52, 60, 32);
        Stage stage = crowded(2, 480, 270, taken);
        List<Box> icons = icons(stage, 2);
        assertTrue(icons.size() > 60, icons.size() + " items");
        for (Box icon : icons) assertFalse(icon.x() < taken.right() && taken.x() < icon.right() && icon.y() < taken.bottom() && taken.y() < icon.bottom(), "at " + icon);
        assertTrue(icons.stream().anyMatch(icon -> icon.y() >= 52 && icon.y() < 84), "the cells beside it stay");
        assertTrue(stage.sidebar.places().stream().noneMatch(place -> place.x() < taken.right() && taken.x() < place.right() && place.y() < taken.bottom() - 18 && taken.y() + 18 < place.bottom()), stage.sidebar.places().toString());
    }

    @Test
    void aStripBesideTheContainerLeavesNoEmptyColumn() {
        Settings.SIDE.set("Left");
        Stage stage = crowded(2, 427, 240, new Box(125 - 30, 0, 30, 240));
        List<Box> icons = icons(stage, 2);
        assertEquals(4, icons.stream().map(Box::x).distinct().count());
        Box field = field(stage);
        assertTrue(field.right() <= 95 && field.right() - icons.stream().mapToInt(Box::right).max().orElseThrow() < 3, "as wide as the list: " + field);
    }

    @Test
    void asManyColumnsAndRowsAsYouLike() {
        Stage stage = crowded(1, 1280, 720);
        assertEquals(12, icons(stage, 1).stream().map(Box::x).distinct().count());
        Settings.COLUMNS.set(5);
        Settings.ROWS.set(10);
        List<Box> icons = icons(stage, 1);
        assertEquals(50, icons.size());
        assertEquals(5, icons.stream().map(Box::x).distinct().count());
        assertTrue(icons.stream().mapToInt(Box::right).max().orElseThrow() >= 1280 - 7, "still at the wall");
        Box field = field(stage);
        int gap = field.y() - icons.stream().mapToInt(Box::bottom).max().orElseThrow();
        assertTrue(gap >= 0 && gap < 12, "right above the search: " + gap);
        assertTrue(field.bottom() >= 720 - 7);
    }

    @Test
    void aPageDownSkipsNothingBesideWhatIsInTheWay() {
        Box taken = new Box(330, 52, 60, 32);
        Stage paged = crowded(1, 480, 270, taken), walked = crowded(1, 480, 270, taken);
        int full = items(paged, 3).size();
        for (Stage stage : List.of(paged, walked)) {
            stage.ui.focusNext("query");
            stage.ui.invalidate();
            stage.frame(4);
            stage.keys(Key.TAB);
            assertEquals("grid", stage.ui.focus());
            stage.keys(Key.RIGHT, Key.LEFT);
        }
        paged.keys(Key.PAGE_DOWN);
        List<Integer> first = new ArrayList<>(List.of(walked.sidebar.chosen()));
        for (int i = 0; i < full; i++) {
            walked.keys(Key.RIGHT);
            first.add(walked.sidebar.chosen());
        }
        int at = first.indexOf(paged.sidebar.chosen());
        assertTrue(at > full / 2, "the second page starts at " + at + " after " + full + " items");
    }

    @Test
    void theTooltipIsForTheItemUnderThePointerOrTheOneTheKeysChose() {
        Stage stage = open("");
        assertEquals(-1, stage.sidebar.tipped());
        stage.ui.point(700, 100);
        stage.frame(3);
        assertEquals(stage.sidebar.under(), stage.sidebar.tipped());
        assertEquals(-1, stage.sidebar.tipX(), "beside the pointer");
        stage.ui.point(10, 10);
        stage.frame(4);
        assertEquals(-1, stage.sidebar.tipped());
        stage.sidebar.find();
        stage.frame(5);
        stage.keys(Key.TAB);
        stage.frame(6);
        assertTrue(stage.sidebar.tipped() >= 0 && stage.sidebar.tipX() > 330, "beside the chosen cell");
    }

    @ParameterizedTest
    @CsvSource({"1920,1080", "3440,1440"})
    void aHugeScreenShowsEveryItemItHasRoomFor(int wide, int high) {
        many();
        Stage stage = stage(1, wide, high).sidebar("");
        Map<Long, float[]> shown = items(stage, 2);
        long places = shown.values().stream().map(at -> at[0] + "," + at[1]).distinct().count();
        assertEquals(shown.size(), places, "every icon has its own place");
        assertEquals((high - 5 - 17 - 10 + 2) / 18 * 12, shown.size());
        stage.ui.point(wide - 50, high / 2.0);
        for (int i = 0; i < 40; i++) {
            stage.ui.wheel(i < 30 ? -9 : 9);
            stage.frame(2 + i * .02f);
        }
        for (String query : List.of("odd", "even", "lantern", "odd", "")) {
            Results.typed(query);
            stage.frame(stage.ui.now() + .02f);
        }
        assertFalse(stage.ui.quads.full(), "nothing is left out, not even while it moves");
    }

    @Test
    void theKeyboardAloneReachesItemsAndBookmarks() {
        Stage stage = open("bow");
        for (String name : List.of("Ambersong", "Emberfall")) stage.pin(name);
        stage.ui.focusNext("query");
        stage.ui.invalidate();
        stage.frame(3);
        assertTrue(stage.ui.typing());
        stage.keys(Key.TAB);
        assertEquals("pin WEAPON/Ambersong", stage.ui.focus());
        assertEquals(Library.find("Ambersong"), stage.sidebar.chosen());
        stage.keys(Key.ENTER);
        assertEquals(List.of(Library.find("Ambersong")), stage.room.opened);
        stage.keys(Key.TAB, Key.TAB);
        assertEquals("grid", stage.ui.focus());
        int first = stage.sidebar.chosen();
        stage.keys(Key.RIGHT);
        int second = stage.sidebar.chosen();
        assertNotEquals(first, second);
        stage.keys(Key.ENTER);
        assertEquals(second, stage.room.opened.getLast());
        stage.keys(Key.ESCAPE);
        assertEquals("", stage.ui.focus());
        assertEquals("bow", Results.last(), "leaving keeps the search");
    }
}
