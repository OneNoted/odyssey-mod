package odyssey;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import odyssey.home.HomeView;
import odyssey.lookup.Catalogue;
import odyssey.lookup.Library;
import odyssey.lookup.LookupView;
import odyssey.preview.Folk;
import odyssey.preview.HomeScenes;
import odyssey.preview.Preview.Stage;
import odyssey.ui.Audit;
import odyssey.ui.Key;
import odyssey.ui.Node;
import odyssey.ui.Paint;
import odyssey.ui.Parts;
import odyssey.ui.Quads;
import odyssey.ui.Theme;
import odyssey.ui.Ui;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

final class HugeTest {
    private static final int SHEET = 1600;
    private static Catalogue usual;

    @BeforeAll
    static void many() {
        Stage.library();
        usual = Library.snapshot().catalogue();
        StringBuilder many = new StringBuilder("[");
        for (int i = 0; i < 20000; i++) many.append(i == 0 ? "" : ",").append("{\"displayName\":\"Lantern ").append(i).append("\",\"type\":\"weapon\",\"subType\":\"bow\",\"tier\":\"mythic\",\"requirements\":{\"level\":").append(i % 100).append("}}");
        Library.show(Catalogue.parse(Map.of("items", many.append("]").toString().getBytes(StandardCharsets.UTF_8))));
    }

    @AfterAll
    static void usual() {
        Library.show(usual);
        Folk.gather(12, 4);
    }

    private static Stage stage(int wide, int high) { return new Stage(Screen.letters(), 1, Screen.MAIN, Screen.ACCENT, true, wide, high); }

    private static int sprites(Quads q) {
        int out = 0;
        for (int i = 0; i < q.count(); i++) if ((q.flags(i) & 7) == Quads.TILE) out++;
        return out;
    }

    @ParameterizedTest
    @CsvSource({"3440,1440", "3840,2160"})
    void lookupKeepsItsDetailsButtonsAndFocusInAHugeWindow(int wide, int high) {
        Stage stage = stage(wide, high);
        stage.ui.open(new LookupView(""), 0);
        stage.frame(1);
        assertFalse(stage.ui.quads.full(), "something is left out");
        int items = sprites(stage.ui.quads);
        assertTrue(items > 300 && items <= SHEET, items + " items at once");
        assertTrue(stage.ui.quads.count() < Quads.MAX / 2, stage.ui.quads.count() + " records");
        stage.plain = true;
        stage.frame(2);
        List<String> texts = stage.ui.labels().stream().map(Paint.Label::text).toList();
        assertTrue(texts.contains("Lantern 99") && texts.contains("Mythic bow"), texts.toString());
        stage.plain = false;
        Audit audit = new Audit(stage.ui, () -> stage.frame(3));
        assertEquals(List.of(), audit.look());
        assertEquals(List.of(), audit.tab());
        stage.ui.focusNext("query");
        stage.ui.invalidate();
        stage.frame(4);
        for (int i = 0; i < 30; i++) stage.keys(Key.DOWN);
        assertTrue(stage.ui.scrolling() > 0 && !stage.ui.quads.full());
    }

    @ParameterizedTest
    @CsvSource({"3440,1440", "3840,2160"})
    void aFullGuildAndAnEmptyPageFitToo(int wide, int high) {
        Stage stage = stage(wide, high);
        HomeScenes.home(stage, () -> Folk.gather(200, 60));
        stage.frame(1);
        for (int i = 0; i < 6; i++) {
            stage.ui.wheel(-9);
            stage.frame(2 + i);
            assertFalse(stage.ui.quads.full(), "something is left out");
        }
        assertTrue(stage.ui.view() instanceof HomeView);
        Stage empty = stage(wide, high);
        HomeScenes.play("home-unlinked", empty);
        empty.frame(1);
        assertTrue(empty.ui.quads.count() < 1200, empty.ui.quads.count() + " records on a page with three lines of text");
    }

    @Test
    void whenTheLimitIsReachedItemsGiveWayAndNeverWordsButtonsOrFocus() {
        Stage stage = stage(1200, 800);
        stage.ui.open(new Ui.View() {
            @Override
            public String title() { return "Test"; }

            @Override
            public Node build(Ui ui) {
                Node items = Node.stack().size(1000, 700).paint(p -> { for (int i = 0; i < 2 * Quads.MAX; i++) p.sprite("icon", i % 50 * 20, i / 50, Theme.WHITE); });
                return Node.stack(items.at(0, 0), new Parts(ui).button("Save", null, Parts.Kind.MAIN, () -> {}).at(0, 720), Node.text("Written last", Theme.TEXT).at(200, 725)).size(1200, 800);
            }
        }, 0);
        stage.frame(1);
        int bare = stage.ui.quads.count();
        assertTrue(stage.ui.quads.full() && sprites(stage.ui.quads) == Quads.MAX - Quads.SPARE, sprites(stage.ui.quads) + " items");
        assertTrue(bare > Quads.MAX - Quads.SPARE + 10, "the button and the words are there");
        stage.keys(Key.TAB);
        assertTrue(stage.ui.quads.count() > bare, "and so is the focus");
    }

    @Test
    void theScrollBarStaysOnWholeDotsWhereverTheListIs() {
        Stage stage = new Stage(Screen.letters(), 4, Screen.MAIN, Screen.ACCENT, true);
        HomeScenes.home(stage, () -> Folk.gather(150, 10));
        stage.frame(1);
        Quads q = stage.ui.quads;
        int seen = 0;
        for (int step = 0; step < 40; step++) {
            stage.keys(step == 0 ? Key.TAB : Key.DOWN);
            for (int i = 0; i < q.count(); i++) if (Math.abs(q.factor(i)) % 1 != 0) {
                seen++;
                assertEquals(0, (q.top(i) + stage.ui.scrolled(q.factor(i))) % 4, "after " + step + " steps");
            }
        }
        assertTrue(seen > 30 && stage.ui.scrolling() > 0, seen + " bars");
    }
}
