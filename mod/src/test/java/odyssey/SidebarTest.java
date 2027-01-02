package odyssey;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import odyssey.lookup.Catalogue;
import odyssey.lookup.Library;
import odyssey.lookup.LookupView;
import odyssey.lookup.Names;
import odyssey.lookup.Results;
import odyssey.preview.Preview.Stage;
import odyssey.preview.Room;
import odyssey.settings.Settings;
import odyssey.sidebar.Bookmarks;
import odyssey.sidebar.Box;
import odyssey.sidebar.SidebarView;
import odyssey.ui.Audit;
import odyssey.ui.Key;
import odyssey.ui.Motion;
import odyssey.ui.Quads;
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

    private static Stage stage(int scale, int wide, int high) { return Screen.stage(scale, false, wide, high); }

    private static Stage chosen(String query, int scale, int wide, int high, Consumer<Room> furnish) {
        Stage stage = stage(scale, wide, high).sidebar(query, furnish);
        stage.frame(2);
        stage.sidebar.find();
        stage.frame(3);
        return stage;
    }

    private static Stage chosen(String query, int scale, int wide, int high) { return chosen(query, scale, wide, high, room -> {}); }

    private static void focus(Stage stage, String key) {
        stage.ui.focusNext(key);
        stage.ui.invalidate();
        stage.frame(stage.ui.now() + 1);
    }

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
    void theItemPageRemovesAndRestoresItsBookmark(@TempDir Path folder) throws IOException {
        Stage.library();
        Stage stage = Screen.stage(2, true);
        int id = Library.find("Ambersong");
        Path file = folder.resolve("bookmarks.txt");
        Audit audit = new Audit(stage.ui, () -> {});
        for (boolean pinned : new boolean[] {true, false}) {
            Bookmarks pins = new Bookmarks(file, problem -> fail(problem));
            try {
                SidebarView sidebar = new SidebarView(pins);
                sidebar.enter(new Room(480, 270));
                stage.ui.open(sidebar, 0);
                stage.frame(0);
                if (pinned) sidebar.pin(id);
                stage.frame(.1f);
                assertEquals(pinned, audit.has("pin WEAPON/Ambersong"));

                stage.ui.open(new LookupView(id, false, pins), 0);
                stage.hover("Bookmark");
                assertEquals(pinned ? "Bookmark, on" : "Bookmark", stage.ui.spoken()[0]);
                stage.press("Bookmark");
                assertEquals(pinned ? "Bookmark" : "Bookmark, on", stage.ui.spoken()[0]);

                stage.ui.open(sidebar, 0);
                stage.frame(.4f);
                assertEquals(!pinned, audit.has("pin WEAPON/Ambersong"));
            } finally {
                pins.flush();
            }
            assertEquals(pinned ? List.of() : List.of("WEAPON/Ambersong"), Files.readAllLines(file));
        }
    }

    @Test
    void theBookmarkButtonIsHiddenWithTheSidebar() {
        Settings.SIDEBAR.set(false);
        Stage stage = Screen.stage(2, true);
        stage.lookup("Ambersong", -60, -40);
        Audit audit = new Audit(stage.ui, () -> {});
        assertTrue(audit.has("button Shopping list"));
        assertFalse(audit.has("button Bookmark"));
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

    private static String shown(Stage stage) { return Screen.told(stage, stage.ui.now() + 1); }

    private static byte[] json(Object value) { return new Gson().toJson(value).getBytes(StandardCharsets.UTF_8); }

    private static void show(Map<String, byte[]> lists) {
        if (usual != null) return;
        stage(1, 480, 270).sidebar("");
        usual = Library.snapshot().catalogue();
        Library.show(Catalogue.parse(lists));
    }

    private static void many() {
        show(Map.of("items", json(IntStream.range(0, 4000).mapToObj(i -> Map.of("displayName", "Lantern " + i + (i % 2 == 0 ? " Odd" : " Even"), "type", "weapon", "subType", "bow", "tier", "mythic", "requirements", Map.of("level", i % 100))).toList())));
    }

    private static void recipes(int many, int materials, String longest) {
        List<String> names = Stream.concat(IntStream.range(0, materials).mapToObj(i -> "Moss " + (char) ('A' + i)), Stream.of(longest)).toList();
        show(Map.of("items", json(names.stream().map(name -> Map.of("displayName", name, "internalName", name, "type", "material")).toList()),
            "recipes", json(IntStream.range(0, many).mapToObj(i -> Map.of("type", "boots", "skill", "tailoring", "level", Map.of("minimum", i * 2 + 1, "maximum", i * 2 + 2),
                "materials", IntStream.range(0, 1 + i % materials).mapToObj(k -> Map.of("item", i % 5 == 3 && k == 0 ? longest : names.get(k), "amount", k + 2)).toList())).toList())));
    }

    private static boolean meet(Box a, Box b) { return a.x() < b.right() && b.x() < a.right() && a.y() < b.bottom() && b.y() < a.bottom(); }

    @Test
    void theKeyboardAloneReachesItemsAndBookmarks() {
        Stage stage = open("bow");
        for (String name : List.of("Ambersong", "Emberfall")) stage.pin(name);
        focus(stage, "query");
        assertTrue(stage.ui.typing());
        stage.keys(Key.TAB);
        assertEquals("pin WEAPON/Ambersong", stage.ui.focus());
        assertEquals(Library.find("Ambersong"), stage.sidebar.chosen());
        stage.keys(Key.ENTER);
        assertEquals(List.of(Library.find("Ambersong")), stage.room.opened);
        stage.keys(Key.TAB, Key.TAB);
        assertEquals("grid", stage.ui.focus());
        int first = stage.sidebar.chosen();
        stage.keys(Key.DOWN);
        int below = stage.sidebar.chosen();
        stage.keys(Key.UP);
        assertEquals(first, stage.sidebar.chosen());
        stage.keys(Key.RIGHT);
        int second = stage.sidebar.chosen();
        assertEquals(3, Set.of(first, below, second).size());
        stage.keys(Key.ENTER);
        assertEquals(second, stage.room.opened.getLast());
        stage.keys(Key.ESCAPE);
        assertEquals("", stage.ui.focus());
        assertEquals("bow", Results.last(), "leaving keeps the search");
    }
}
