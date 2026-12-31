package odyssey.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.function.Function;
import odyssey.Screen;
import odyssey.preview.Preview.Stage;
import org.junit.jupiter.api.Test;

final class PageTest {
    private Stage stage;

    private void open(Function<Parts, Node> body) throws IOException {
        stage = Screen.stage(2, false);
        stage.ui.open(Screen.view(ui -> new Parts(ui).page(null, body.apply(new Parts(ui)), null)), 0);
        stage.frame(1);
    }

    private static Node thing(String name) { return Node.stack().size(100, 20).key(name).says(name, "Row", "", "").paint(p -> p.box(0, 0, 100, 20).fill(-1)); }

    private static Node split(Node side, Node list) { return Node.row(side.width(147), list.scroll().rail(-7).grow(1)).gap(12); }

    private static Node things(int count) {
        Node out = Node.column().gap(2);
        for (int i = 0; i < count; i++) out.with(thing("Row " + i));
        return out;
    }

    private int moving(float now) {
        stage.frame(now);
        int out = 0;
        for (int i = 0; i < stage.ui.quads.count(); i++) {
            var data = stage.ui.quads.data();
            int at = i * Quads.BYTES, curve = data.getInt(at + Quads.CURVE);
            boolean changes = (curve >>> 16 & 255) != curve >>> 24 || data.getLong(at + Quads.MOVE) != 0;
            if (changes && data.getFloat(at + Quads.START) + (curve >>> 4 & 0xFFF) / 1000f > now) out++;
        }
        return out;
    }

    @Test
    void aListOfAnyLengthDrawsOnlyWhatIsNear() throws IOException {
        open(parts -> split(Node.column(), things(100)));
        int few = stage.ui.quads.count();
        open(parts -> split(Node.column(), things(1000)));
        assertEquals(few, stage.ui.quads.count(), "a longer list draws more");
        stage.press("Row 700");
        stage.frame(2);
        assertTrue(stage.ui.on("Row 700"));
        assertTrue(stage.ui.quads.count() < 2 * few, stage.ui.quads.count() + " records, " + few + " at the top");
    }

    @Test
    void arrowsGoToWhatLiesThatWay() throws IOException {
        open(parts -> split(Node.column(thing("One"), thing("Two")), things(9)));
        stage.press("Row 0");
        StringBuilder way = new StringBuilder();
        for (Key key : new Key[] {Key.DOWN, Key.LEFT, Key.DOWN, Key.UP, Key.RIGHT, Key.DOWN}) {
            stage.keys(key);
            way.append(stage.ui.focus()).append(' ');
        }
        assertEquals("Row 1 Two Two One Row 0 Row 1 ", way.toString());
    }

    @Test
    void onlyABarMovesWhenThePageChanges() throws IOException {
        double[] share = {.5};
        String[] said = {"One"};
        open(parts -> split(Node.column(Node.text(said[0], -1), Kit.thin(0, share[0], false)), Node.column()));
        assertEquals(0, moving(1.1f), "nothing moves when a page opens");
        share[0] = .8;
        stage.ui.invalidate();
        assertEquals(3, moving(2), "the bar, its light and its tip");
        said[0] = "Six";
        stage.ui.invalidate();
        assertEquals(0, moving(3), "the words are there at once");
    }
}
