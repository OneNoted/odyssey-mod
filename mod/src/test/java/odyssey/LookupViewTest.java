package odyssey;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import odyssey.lookup.Catalogue;
import odyssey.lookup.Library;
import odyssey.lookup.LookupView;
import odyssey.lookup.Results;
import odyssey.lookup.Search;
import odyssey.preview.Preview.Stage;
import odyssey.ui.Audit;
import odyssey.ui.Key;
import odyssey.ui.Paint;
import odyssey.ui.Spans;
import odyssey.ui.Ui;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

final class LookupViewTest {
    private static final String FILTER = "#walkspeed>15";

    @AfterEach
    void forget() { Results.typed(""); }

    private static Stage open() {
        Stage.library();
        Stage stage = Screen.stage(2, true);
        stage.ui.open(new LookupView(""), 0);
        return stage;
    }

    private static String count(Ui ui, float now) {
        ui.frame(now, 960, 540, 2, true, true);
        return ui.labels().stream().map(Paint.Label::text).filter(text -> text.matches("(.*, )?[0-9,]+")).findFirst().orElse("");
    }

    @ParameterizedTest
    @ValueSource(strings = {"mythic", FILTER})
    void aClearedFilterIsGone(String query) {
        Stage stage = open();
        String all = count(stage.ui, 1);
        assertEquals("%,d".formatted(Library.snapshot().catalogue().size()), all);
        stage.ui.focusNext("query");
        stage.ui.invalidate();
        count(stage.ui, 2);
        stage.ui.type(query);
        assertNotEquals(all, count(stage.ui, 3));
        stage.ui.key(Key.ESCAPE, false, false);
        assertEquals(all, count(stage.ui, 4));
    }

    @Test
    void anEnemyInManyPlacesIsNamedOnce() {
        Stage stage = open();
        Catalogue usual = Library.snapshot().catalogue();
        try {
            Library.show(Catalogue.parse(Map.of("items", """
                [{"displayName":"Glow fin","type":"ingredient","tier":"TIER_3","droppedBy":[
                  {"name":"Lark","coords":[[1,2,3,4],[5,6,7,8],[9,10,11,12]]},{"name":"Wren","coords":[[1,2,3,4]]}]}]
                """.getBytes(StandardCharsets.UTF_8))));
            stage.ui.open(new LookupView("Glow fin"), 5);
            count(stage.ui, 6);
            assertEquals(List.of("From Lark", "From Wren"), stage.ui.labels().stream().map(Paint.Label::text).filter(text -> text.startsWith("From ")).toList());
        } finally {
            Library.show(usual);
        }
    }

    @Test
    void aSearchInTheSidebarDoesNotShowUpInLookup() {
        Stage stage = open();
        Library.Snapshot data = Library.snapshot();
        data.search().run("mythic", new int[data.catalogue().size()]);
        stage.ui.open(new LookupView(""), 5);
        assertEquals("%,d".formatted(data.catalogue().size()), count(stage.ui, 6));
    }

    @ParameterizedTest
    @ValueSource(strings = {"query", "grid"})
    void theMenuKeyDoesWhatARightClickDoes(String focus) {
        Stage keys = open(), mouse = open();
        for (Stage stage : List.of(keys, mouse)) {
            stage.ui.open(new LookupView("oak plank"), 0);
            stage.frame(.1f);
        }
        keys.ui.focusNext(focus);
        keys.ui.invalidate();
        keys.frame(.2f);
        String plank = said(keys.ui);
        assertTrue(plank.startsWith("Oak Plank, 1 of "), plank);
        int[] grid = Spans.of(mouse.ui, "grid");
        mouse.ui.point((grid[0] + 10) * 2, (grid[1] + 10) * 2);
        mouse.frame(.2f);
        assertEquals(plank, said(mouse.ui));
        mouse.ui.press(true);
        mouse.ui.release();
        mouse.point(-10, -10);
        keys.ui.key(Key.MENU, false, false);
        keys.frame(.4f);
        assertNotEquals(plank, said(keys.ui));
        assertEquals(said(mouse.ui), said(keys.ui));
        keys.ui.key(Key.ESCAPE, false, false);
        keys.frame(.5f);
        assertEquals(plank, said(keys.ui));
    }

    private static String said(Ui ui) { return new Audit(ui, () -> {}).said(); }

    @Test
    void theRehearsalHasItsOwnItemsAndNoPlaces() {
        open();
        Ui ui = Screen.stage(2, true).ui;
        ui.open(LookupView.rehearsal(), 0);
        for (int i = 0; i < 40; i++) {
            ui.point(150 + i * 8, 120 + i % 5 * 32);
            ui.frame(i, 960, 540, 2, true, true);
            List<String> texts = ui.labels().stream().map(Paint.Label::text).toList();
            assertTrue(texts.stream().anyMatch(text -> text.startsWith("Sample ")), texts.toString());
            assertTrue(texts.stream().noneMatch(text -> text.contains(" near ")), texts.toString());
            assertNull(ui.chart());
        }
    }

    @Test
    void rehearsingNeverTouchesASearchThatIsRunning() throws InterruptedException {
        open();
        Library.Snapshot data = Library.snapshot();
        Search search = data.search();
        List<String> queries = List.of("mythic bow", FILTER, "ember", "ring 40");
        int[][] wanted = queries.stream().map(query -> find(search, query, data.catalogue().size())).toArray(int[][]::new);
        AtomicReference<Throwable> broken = new AtomicReference<>();
        AtomicBoolean done = new AtomicBoolean();
        Thread rehearsal = new Thread(() -> {
            Ui ui = Screen.stage(2, true).ui;
            for (int i = 0; !done.get(); i++) {
                ui.open(LookupView.rehearsal(), i);
                ui.frame(i, 960, 540, 2, true, false);
            }
        });
        rehearsal.setUncaughtExceptionHandler((thread, why) -> broken.set(why));
        rehearsal.start();
        try {
            for (int i = 0; i < 20_000; i++) assertArrayEquals(wanted[i % wanted.length], find(search, queries.get(i % wanted.length), data.catalogue().size()), queries.get(i % wanted.length));
        } finally {
            done.set(true);
            rehearsal.join();
        }
        assertNull(broken.get());
    }

    private static int[] find(Search search, String query, int size) {
        int[] out = new int[size];
        return Arrays.copyOf(out, search.run(query, out));
    }
}
