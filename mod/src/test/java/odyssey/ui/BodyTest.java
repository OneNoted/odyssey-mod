package odyssey.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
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
    private static Stage stage(Letters letters, int level, boolean big, boolean living) {
        Stage stage = Screen.stage(1, true, big ? 672 : 480, big ? 422 : 270);
        stage.living = living;
        HomeScenes.home(stage, () -> Folk.gather(12, 4));
        Model.accept(new Model.Access("member", Folk.ME, IntStream.range(0, 4).mapToObj(i -> new Model.Account("00000000-0000-4000-8000-00000000000" + i, "Tansy" + i, i == 0, null)).toList(), true, null, null, null));
        Model.accept(new Model.Me(level, null, null, null, null, null, null, null, Map.of()));
        Progress all = Invented.progress();
        stage.ui.open(new LevelView(() -> new Progress(level, all.xp(), all.from(), all.to(), all.coins(), all.pay(), 0, null, Map.of()), Folk.DOOR), 0);
        stage.frame(1);
        return stage;
    }

    @ParameterizedTest
    @ValueSource(ints = {5, 15, 25, 35, 45, 55})
    void everythingABodyDrawsStaysInItsPlace(int level) throws IOException {
        Letters letters = Screen.letters();
        for (boolean big : new boolean[] {false, true}) {
            Stage shader = stage(letters, level, big, true), sign = stage(letters, level, big, false);
            List<int[]> places = new ArrayList<>();
            find(shader.ui.window(), null, places);
            assertEquals(7, places.size(), "one large body and six in the list");
            assertEquals(0, apart(letters, shader, sign, places), (big ? "large" : "small") + ": dots outside its place");
        }
    }

    private static void find(Node node, Node parent, List<int[]> out) {
        if ("body".equals(node.key)) {
            Node place = parent.size[0] == parent.size[1] ? parent : node;
            int more = place == node ? (parent.size[1] - node.size[1]) / 2 : 0;
            out.add(new int[] {place.at[0] - more, place.at[1] - more, place.at[0] + place.size[0] + more, place.at[1] + place.size[1] + more});
        }
        for (Node kid : node.kids) find(kid, node, out);
    }

    private static boolean star(Quads q, int x, int y) {
        for (int i = 0; i < q.count(); i++) if ((q.color(i, 0) & 0xFFFFFF) == (Stars.COLOR & 0xFFFFFF) && q.left(i) == x && q.top(i) == y) return true;
        return false;
    }

    private static int apart(Letters letters, Stage one, Stage two, List<int[]> places) throws IOException {
        int w = one.ui.width(), h = one.ui.height(), out = 0;
        ByteBuffer a = Screen.gl().draw(one.ui, w, h, false), b = Screen.gl().draw(two.ui, w, h, false);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int left = x, top = y;
            if (places.stream().anyMatch(place -> left >= place[0] && left < place[2] && top >= place[1] && top < place[3])) continue;
            for (int c = 0, at = ((h - 1 - y) * w + x) * 4; c < 3; c++) if (Math.abs((a.get(at + c) & 255) - (b.get(at + c) & 255)) > 2 && !star(one.ui.quads, x, y) && !star(two.ui.quads, x, y)) {
                out++;
                break;
            }
        }
        return out;
    }
}
