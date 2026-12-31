package odyssey.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import odyssey.Screen;
import odyssey.preview.Folk;
import odyssey.preview.Gl;
import odyssey.preview.HomeScenes;
import odyssey.preview.Invented;
import odyssey.preview.Preview.Stage;
import org.junit.jupiter.api.Test;

final class NightTest {
    private static final int DOT = 2;

    private static Stage stage(boolean still) throws IOException { return new Stage(Screen.letters(), DOT, 0xFF4F7DF3, 0xFFC4D7FF, still, 640, 360); }

    private static Stage empty() throws IOException {
        Stage stage = stage(true);
        stage.ui.open(new Ui.View() {
            @Override
            public String title() { return "Test"; }

            @Override
            public Node build(Ui ui) { return new Parts(ui).window(); }
        }, 0);
        stage.frame(1);
        return stage;
    }

    private static List<int[]> stars(Ui ui) {
        List<int[]> out = new ArrayList<>();
        for (int i = 0; i < ui.quads.count(); i++) if ((ui.quads.color(i, 0) & 0xFFFFFF) == (Stars.COLOR & 0xFFFFFF)) out.add(new int[] {ui.quads.left(i), ui.quads.top(i)});
        return out;
    }

    @Test
    void noCloudIsEverBrighterThanTheTextWasChosenFor() throws IOException {
        Stage stage = empty();
        Gl gl = Screen.gl();
        int w = stage.ui.width(), h = stage.ui.height(), limit = Kit.bright(stage.ui.theme()), most = 0;
        List<int[]> stars = stars(stage.ui);
        for (int minute = 1; minute <= 12; minute++) {
            gl.drift = minute * 60;
            ByteBuffer pixels = gl.draw(stage.ui, w, h, true);
            for (int y = 8; y < h - 8; y++) for (int x = 8; x < w - 8; x++) for (int c = 0; c < 3; c++) {
                int got = pixels.get(((h - 1 - y) * w + x) * 4 + c) & 255, left = x, top = y;
                most = Math.max(most, c == 2 ? got : 0);
                if (got > (limit >> 16 - 8 * c & 255) + 1 && stars.stream().noneMatch(star -> left >= star[0] && left < star[0] + DOT && top >= star[1] && top < star[1] + DOT)) throw new AssertionError("colour " + c + " is " + got + " at " + x + ", " + y + " after " + minute + " minutes");
            }
        }
        assertTrue(most > 70, "there are no clouds, the brightest blue is " + most);
    }

    @Test
    void withoutMotionTheCloudsStandStill() throws IOException {
        for (boolean still : new boolean[] {false, true}) {
            Stage stage = stage(still);
            stage.frame(1);
            assertEquals(still ? 4 : 0, stage.ui.frame().getInt(12) & 4);
        }
    }

    @Test
    void starsKeepAwayFromEverythingWrittenAndFromTheTabs() throws IOException {
        int seen = 0;
        for (String page : new String[] {"home", "home-old", "home-unlinked", "level"}) {
            Stage stage = stage(true);
            if (page.equals("level")) stage.level(Invented.progress());
            else HomeScenes.play(page, stage);
            stage.frame(1);
            Quads q = stage.ui.quads;
            for (int[] star : stars(stage.ui)) {
                seen++;
                assertTrue(star[1] >= Kit.HEAD * DOT, page + ": a star between the tabs");
                for (int i = 0; i < q.count(); i++) if ((q.flags(i) & 7) == Quads.GLYPH) {
                    int far = Math.max(Math.max(q.left(i) - star[0], star[0] - q.left(i) - q.width(i)), Math.max(q.top(i) - star[1], star[1] - q.top(i) - q.height(i)));
                    assertTrue(far >= 4 * DOT, page + ": a star is " + far / DOT + " dots from a letter");
                }
            }
        }
        assertTrue(seen > 40, seen + " stars");
        Folk.gather(12, 4);
    }

    @Test
    void highContrastHasNeitherCloudsNorStars() throws IOException {
        Stage stage = empty();
        stage.ui.theme(new Theme(0xFF4F7DF3, 0xFFC4D7FF, true));
        stage.frame(2);
        assertTrue(!stage.ui.clouded() && stars(stage.ui).isEmpty());
    }
}
