package odyssey;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import odyssey.lookup.Catalogue;
import odyssey.lookup.Library;
import odyssey.lookup.LookupView;
import odyssey.lookup.Results;
import odyssey.lookup.Search;
import odyssey.preview.Preview.Stage;
import odyssey.ui.Audit;
import odyssey.ui.Key;
import odyssey.ui.Paint;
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
        stage.ui.open(new LookupView("", stage.bookmarks), 0);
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
            stage.ui.open(new LookupView("Glow fin", stage.bookmarks), 5);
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
        stage.ui.open(new LookupView("", stage.bookmarks), 5);
        assertEquals("%,d".formatted(data.catalogue().size()), count(stage.ui, 6));
    }

    private static String said(Ui ui) { return new Audit(ui, () -> {}).said(); }

    private static int[] find(Search search, String query, int size) {
        int[] out = new int[size];
        return Arrays.copyOf(out, search.run(query, out));
    }
}
