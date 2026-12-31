package odyssey.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Map;
import java.util.stream.IntStream;
import odyssey.Screen;
import odyssey.level.LevelView;
import odyssey.level.Progress;
import odyssey.net.Model;
import odyssey.preview.Folk;
import odyssey.preview.HomeScenes;
import odyssey.preview.Invented;
import odyssey.preview.Letters;
import odyssey.preview.Preview.Stage;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

final class BodyTest {
    private static Stage stage(Letters letters, String page, int level, boolean big, boolean living) {
        Stage stage = new Stage(letters, 1, 0xFF4F7DF3, 0xFFC4D7FF, true, big ? 672 : 480, big ? 422 : 270);
        stage.living = living;
        HomeScenes.home(stage, () -> Folk.gather(12, 4));
        Model.accept(new Model.Access("member", Folk.ME, IntStream.range(0, 4).mapToObj(i -> new Model.Account("00000000-0000-4000-8000-00000000000" + i, "Tansy" + i, i == 0, null)).toList(), true, null, null, null));
        Model.accept(new Model.Me(level, null, null, null, null, null, null, null, Map.of()));
        Progress all = Invented.progress();
        if (page.equals("Level")) stage.ui.open(new LevelView(() -> new Progress(level, all.xp(), all.from(), all.to(), all.coins(), all.pay(), 0, null, Map.of()), Folk.DOOR), 0);
        stage.frame(1);
        return stage;
    }

    @ParameterizedTest
    @ValueSource(ints = {5, 15, 25, 35, 45, 55})
    void everythingABodyDrawsStaysBetweenTheTabsAndTheName(int level) throws IOException {
        Letters letters = Screen.letters();
        for (String page : new String[] {"Home", "Level"}) for (boolean big : new boolean[] {false, true}) {
            Stage shader = stage(letters, page, level, big, true), sign = stage(letters, page, level, big, false), other = stage(letters, page, (level + 30) % 60, big, false);
            Node body = shader.ui.window().kids.getFirst().kids.get(1), side = body.kids.getFirst(), name = side.kids.get(1);
            String where = page + (big ? ", large" : "");
            assertEquals(0, apart(shader, sign, side, body.at[1] - 6, name.at[1], shader.ui.height()), where + ": dots outside its place");
            Node place = find(side);
            assertEquals(0, apart(sign, other, side, place.at[1], place.at[1] + place.size[1], name.at[1] + (page.equals("Home") ? name.size[1] : 0)), where + ": dots of the sign outside its place");
        }
    }

    private static Node find(Node node) {
        if ("body".equals(node.key)) return node;
        for (Node kid : node.kids) if (find(kid) instanceof Node found) return found;
        return null;
    }

    private static int apart(Stage one, Stage two, Node side, int top, int bottom, int end) throws IOException {
        int w = one.ui.width(), h = one.ui.height(), out = 0;
        ByteBuffer a = Screen.gl().draw(one.ui, w, h, false), b = Screen.gl().draw(two.ui, w, h, false);
        for (int y = 0; y < end; y++) for (int x = 0; x < side.at[0] + side.size[0]; x++) {
            if (x >= side.at[0] && y >= top && y < bottom) continue;
            for (int c = 0, at = ((h - 1 - y) * w + x) * 4; c < 3; c++) if (Math.abs((a.get(at + c) & 255) - (b.get(at + c) & 255)) > 2) out++;
        }
        return out;
    }
}
