package odyssey.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;
import odyssey.preview.Letters;
import odyssey.preview.PartsView;
import odyssey.preview.Preview;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

final class KeyTest {
    private static final int DOT = 2;

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void touchingLightsAKeyAndPressingSinksIt(boolean contrast) throws IOException {
        Preview.Stage stage = new Preview.Stage(Letters.own(), DOT, 0xFF4F7DF3, 0xFFC4D7FF, true);
        stage.ui.theme(new Theme(0xFF4F7DF3, 0xFFC4D7FF, contrast));
        stage.ui.open(new PartsView(), 0);
        stage.frame(1);
        int[] rest = sign(stage.ui);
        stage.ui.point(rest[3], rest[4]);
        stage.frame(1.001f);
        int[] hot = sign(stage.ui);
        assertEquals(rest[0], hot[0]);
        assertTrue(Color.contrast(hot[2], 0xFF000000) > Color.contrast(rest[2], 0xFF000000) + .2, "touching does not show");
        stage.ui.press();
        stage.frame(1.002f);
        assertEquals(rest[0] + 2 * DOT, sign(stage.ui)[0]);
        stage.ui.release();
        stage.ui.point(0, 0);
        stage.frame(1.003f);
        assertEquals(Arrays.toString(rest), Arrays.toString(sign(stage.ui)));
    }

    @Test
    void anIconSaysItsNameTheMomentItIsTouched() throws IOException {
        Preview.Stage stage = new Preview.Stage(Letters.own(), DOT, 0xFF4F7DF3, 0xFFC4D7FF, true);
        stage.ui.open(new PartsView(), 0);
        stage.frame(1);
        int[] key = sign(stage.ui);
        assertFalse(names(stage.ui, 2).contains("Play"));
        stage.ui.point(key[3], key[4]);
        assertTrue(names(stage.ui, 2.001f).contains("Play"));
        stage.ui.point(0, 0);
        assertFalse(names(stage.ui, 2.002f).contains("Play"));
    }

    @Test
    void inTheSimpleLookNothingShowsThroughAName() throws IOException {
        Preview.Stage stage = new Preview.Stage(Letters.own(), DOT, 0xFF4F7DF3, 0xFFC4D7FF, true);
        stage.ui.open(new Ui.View() {
            @Override
            public String title() { return "Test"; }
            @Override
            public Node build(Ui ui) { return Node.stack(Node.text("Under", Theme.TEXT).at(50, 40), Node.text("Beside", Theme.TEXT).at(150, 40), new Parts(ui).key(Icon.PLAY, "Play", false, () -> {}).at(50, 54)).size(448, 248); }
        }, 0);
        assertEquals(List.of("Under", "Beside"), names(stage.ui, 1));
        stage.point(58, 62);
        assertEquals(List.of("Beside", "Play"), names(stage.ui, 1.001f));
    }

    @Test
    void inAScrolledListOnlyWhatIsUnderTheNameGoes() throws IOException {
        Preview.Stage stage = new Preview.Stage(Letters.own(), DOT, 0xFF4F7DF3, 0xFFC4D7FF, true);
        stage.ui.open(new Ui.View() {
            @Override
            public String title() { return "Test"; }
            @Override
            public Node build(Ui ui) {
                Node list = Node.column(IntStream.range(0, 40).mapToObj(i -> Node.text("Row " + i, Theme.TEXT).height(10)).toArray(Node[]::new)).at(10, 10).size(200, 140).scroll().key("list");
                return Node.stack(list, new Parts(ui).key(Icon.PLAY, "Play", false, () -> {}).at(20, 100)).size(448, 248);
            }
        }, 0);
        names(stage.ui, 1);
        stage.point(30, 40);
        stage.ui.wheel(-3);
        stage.point(400, 240);
        stage.ui.invalidate();
        names(stage.ui, 5);
        List<Paint.Label> before = List.copyOf(stage.ui.labels());
        assertTrue(stage.ui.scrolled() > 20 * DOT, "it has not scrolled: " + stage.ui.scrolled());
        stage.point(28, 108);
        List<String> after = names(stage.ui, 5.001f);
        int top = stage.ui.labels().getLast().y() - 4 * DOT;
        assertEquals("Play", after.getLast());
        List<String> wanted = before.stream().filter(one -> {
            int y = one.y() + Math.round(stage.ui.scrolled() * one.factor());
            return y >= top + 15 * DOT || y + 8 * DOT <= top;
        }).map(Paint.Label::text).toList();
        assertTrue(wanted.size() < before.size(), "nothing was under the name");
        assertEquals(wanted, after.subList(0, after.size() - 1));
    }

    private static List<String> names(Ui ui, float now) {
        ui.frame(now, 480 * DOT, 270 * DOT, DOT, false, true);
        return ui.labels().stream().map(Paint.Label::text).toList();
    }

    private static int[] sign(Ui ui) {
        Quads q = ui.quads;
        for (int i = 0; i < q.count(); i++) {
            if ((q.flags(i) & 7) != Quads.ICON || q.color(i, 1) != Icon.PLAY.top) continue;
            int under = i - 1;
            while (q.height(under) != 17 * DOT) under--;
            return new int[] {q.top(i), q.color(i, 0), q.color(under, 0), q.left(i) + 4, q.top(i) + 4};
        }
        throw new AssertionError("no key");
    }
}
