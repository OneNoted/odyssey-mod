package odyssey;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Stream;
import odyssey.home.HomeView;
import odyssey.level.LevelView;
import odyssey.lookup.LookupView;
import odyssey.lookup.Results;
import odyssey.map.MapView;
import odyssey.preview.Folk;
import odyssey.preview.HomeScenes;
import odyssey.preview.Invented;
import odyssey.preview.Preview.Stage;
import odyssey.settings.Settings;
import odyssey.settings.SettingsView;
import odyssey.ui.Key;
import odyssey.ui.Ui;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

final class CalmTest {
    private static final int W = 960, H = 540;

    private record Rect(int x, int y, int w, int h) {
        boolean holds(int px, int py) { return px >= x && px < x + w && py >= y && py < y + h; }
    }

    private record Act(String name, Consumer<Stage> open, Consumer<Stage> act, Rect... places) {
        @Override
        public String toString() { return name; }
    }

    @AfterEach
    void forget() {
        Folk.gather(12, 4);
        Results.typed("");
        Settings.ROLE_PING.set(true);
    }

    private static Rect in(int x, int y, int w, int h) { return new Rect((x + 16) * 2, (y + 11) * 2, w * 2, h * 2); }
    private static void to(Stage stage, int x, int y) { stage.ui.point((x + 16) * 2, (y + 11) * 2); }
    private static Consumer<Stage> to(int x, int y) { return stage -> to(stage, x, y); }

    private static Consumer<Stage> to(String name) {
        return stage -> {
            int[] at = stage.ui.aim(name);
            stage.ui.point(at[0], at[1]);
        };
    }

    private static Consumer<Stage> click(Consumer<Stage> to) {
        return to.andThen(stage -> {
            stage.ui.press();
            stage.ui.release();
        });
    }

    private static Consumer<Stage> keys(Key... keys) {
        return stage -> {
            for (Key key : keys) {
                stage.ui.key(key, false, false);
                stage.frame(1.9f);
            }
        };
    }

    private static Rect cell(int column, int row) { return in(39 + column * 20, 33 + row * 20, 20, 20); }

    static Stream<Act> acts() {
        Consumer<Stage> settings = to("Roles"), lookup = stage -> stage.lookup("", 70, 105);
        Rect card = in(228, 30, 212, 212);
        return Stream.of(
            new Act("the pointer goes from one setting to another", settings, to("Volume")),
            new Act("and across the groups", to("Chat"), to("World")),
            new Act("and across the tabs", settings, to("tab Settings")),
            new Act("the pointer goes across the item grid", lookup, to(130, 85), cell(1, 3), cell(4, 2), card),
            new Act("far across the item grid", lookup, to(210, 225), cell(1, 3), cell(8, 9), card),
            new Act("and along its shelves", stage -> stage.lookup("", 25, 45), to(25, 145), in(16, 34, 134, 20), in(16, 134, 134, 20), card),
            new Act("the pointer goes across Home's list", stage -> HomeScenes.home(stage, () -> Folk.gather(12, 4)).point(260, 96), to(400, 128)),
            new Act("a letter is typed in Home's search", stage -> {
                HomeScenes.home(stage, () -> Folk.gather(40, 4));
                stage.ui.type("o");
            }, stage -> stage.ui.type("s")),
            new Act("the pointer goes over the shop's cards", stage -> to(HomeScenes.shop(stage, new Folk.Desk()), 230, 60), to(370, 130), in(164, 36, 268, 196)),
            new Act("the wheel turns the shop's page", stage -> to(HomeScenes.shop(stage, new Folk.Desk()), 230, 60), stage -> stage.ui.wheel(-1)),
            new Act("the connection drops while Home is open", stage -> HomeScenes.home(stage, () -> Folk.gather(12, 4)), stage -> Folk.before(odyssey.net.Standing.UNREACHABLE, () -> Folk.gather(12, 4))),
            new Act("and comes back", stage -> HomeScenes.home(stage, () -> Folk.before(odyssey.net.Standing.UNREACHABLE, () -> Folk.gather(12, 4))), stage -> Folk.gather(12, 4)),
            new Act("the pointer goes across the sidebar", stage -> to(stage.sidebar(""), 330, 64), to(400, 118)),
            new Act("the pointer goes over the map's tools", stage -> stage.map(-600, -2300, -1.6), to(17, 215)),
            new Act("the search field gets the focus", settings, click(to("Search"))),
            new Act("the search field loses the focus", click(to("Search")), click(to(300, 230))),
            new Act("a letter is typed", stage -> stage.ui.type("s"), stage -> stage.ui.type("o")),
            new Act("a letter is typed over the item grid", stage -> stage.lookup("b", 70, 105), stage -> stage.ui.type("o")),
            new Act("a letter is typed in the sidebar", stage -> stage.sidebar("b"), stage -> Results.typed("bo")),
            new Act("the caret goes back", stage -> stage.ui.type("sound"), keys(Key.LEFT, Key.LEFT)),
            new Act("a group is clicked", settings, click(to("Items"))),
            new Act("a switch is clicked", settings, click(settings)),
            new Act("a menu opens", settings, click(to("Sound"))),
            new Act("Tab goes on", keys(Key.TAB, Key.TAB), keys(Key.TAB)),
            new Act("the arrow keys go across the item grid", lookup, keys(Key.DOWN, Key.RIGHT), cell(0, 0), cell(1, 0), cell(0, 1), cell(1, 1), cell(1, 3), card, in(228, 0, 212, 30)));
    }

    private static byte[] look(Stage stage, float now) throws IOException {
        stage.frame(now);
        ByteBuffer pixels = Screen.gl().draw(stage.ui, W, H, false);
        byte[] out = new byte[W * H * 4];
        pixels.get(0, out);
        return out;
    }

    private static String changed(byte[] a, byte[] b, Rect... allowed) {
        int left = W, top = H, right = -1, bottom = -1, count = 0;
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
            int at = ((H - 1 - y) * W + x) * 4, px = x, py = y;
            if (a[at] == b[at] && a[at + 1] == b[at + 1] && a[at + 2] == b[at + 2] || Stream.of(allowed).anyMatch(place -> place.holds(px, py))) continue;
            left = Math.min(left, x);
            top = Math.min(top, y);
            right = Math.max(right, x);
            bottom = Math.max(bottom, y);
            count++;
        }
        return count == 0 ? "" : "%d pixels between %d,%d and %d,%d of the window".formatted(count, left / 2 - 16, top / 2 - 11, right / 2 - 16, bottom / 2 - 11);
    }

    @ParameterizedTest
    @MethodSource("acts")
    void theAnswerIsThereInTheSameFrameAndNothingElseMoves(Act act) throws IOException {
        Stage stage = new Stage(Screen.letters(), 2, Screen.MAIN, Screen.ACCENT, false);
        act.open.accept(stage);
        stage.frame(1);
        byte[] before = look(stage, 1.8f);
        act.act.accept(stage);
        byte[] answer = look(stage, 2);
        assertTrue(!changed(before, answer).isEmpty(), "nothing answered");
        for (float later : new float[] {2.016f, 2.05f, 2.1f, 2.2f, 2.5f}) assertEquals("", changed(answer, look(stage, later)), "still changing " + Math.round((later - 2) * 1000) + " ms later");
        if (act.places.length > 0) assertEquals("", changed(before, answer, act.places), "changed away from what was touched");
    }

    private static Stage pages() {
        Stage stage = new Stage(Screen.letters(), 2, Screen.MAIN, Screen.ACCENT, false);
        Stage.library();
        Map<String, Supplier<Ui.View>> tabs = new LinkedHashMap<>();
        Folk.gather(12, 4);
        tabs.put("Home", () -> new HomeView(Folk.FACES, HomeScenes.CLOCK, Folk.DOOR));
        tabs.put("Lookup", () -> new LookupView(""));
        tabs.put("Map", MapView::new);
        tabs.put("Level", () -> new LevelView(Invented::progress, new odyssey.preview.Errands()));
        tabs.put("Settings", () -> new SettingsView(() -> {}));
        stage.ui.tabs(tabs);
        stage.ui.open(tabs.get("Settings").get(), 0);
        stage.frame(1);
        return stage;
    }

    @Test
    void aPageTurnsInOneCalmMovement() {
        Stage stage = pages();
        for (String page : List.of("Map", "Lookup", "Home", "Level", "Home", "Map", "Settings")) {
            stage.ui.show(page);
            stage.frame(2);
            assertTrue(stage.ui.shown(), page + ": its items come later than the page");
            var moving = new java.util.HashSet<Integer>();
            for (int i = 0; i < stage.ui.quads.count(); i++) for (boolean down : new boolean[] {false, true}) {
                float far = stage.ui.quads.shift(i, 2, down), last = Math.abs(far);
                if (far == 0) continue;
                moving.add(i);
                for (float t = 0; t < .3f; t += .004f) {
                    float now = stage.ui.quads.shift(i, 2 + t, down);
                    assertTrue(now * far >= 0 && Math.abs(now) <= last + .01f, page + ": a piece turns back or goes too far");
                    last = Math.abs(now);
                }
                assertTrue(Math.abs(stage.ui.quads.shift(i, 2.18f, down)) <= Math.max(1, Math.abs(far) * .015f), page + " takes longer than 180 ms");
            }
            assertTrue(moving.size() < 40, page + ": " + moving.size() + " pieces move, more than the window, its tabs and the planet");
            stage.frame(3);
        }
    }
}
