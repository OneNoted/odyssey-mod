package odyssey;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.function.Supplier;
import odyssey.lookup.LookupView;
import odyssey.map.MapView;
import odyssey.preview.Preview.Stage;
import odyssey.settings.SettingsView;
import odyssey.ui.Ui;
import org.junit.jupiter.api.Test;

final class GroundTest {
    private static final int W = 960, H = 540, LAST = 304, FRAME = 16;
    private static final double SHADE = .784, CLOSE = .6;

    private enum Page {
        SETTINGS(() -> new SettingsView(() -> {})), LOOKUP(() -> new LookupView("")), MAP(MapView::new);

        final Supplier<Ui.View> view;
        Page(Supplier<Ui.View> view) { this.view = view; }
    }

    private final Stage stage;
    private boolean bright;

    GroundTest() {
        Stage.library();
        stage = Screen.stage(2, false);
    }

    private double at(int ms) throws IOException {
        stage.ui.frame(ms / 1000f, W, H, 2, false, false);
        return light(Screen.gl().draw(stage.ui, W, H, bright));
    }

    private static double light(ByteBuffer pixels) {
        long sum = 0;
        for (int i = 0; i < W * H * 4; i += 4) sum += 2 * (pixels.get(i) & 255) + 5 * (pixels.get(i + 1) & 255) + (pixels.get(i + 2) & 255);
        return sum / 8.0 / W / H;
    }

    private static double shaded(double light) { return light * (1 - SHADE) + 16 * SHADE; }

    private double world() throws IOException {
        stage.ui.covered(false);
        stage.ui.open(Page.SETTINGS.view.get(), 0);
        stage.ui.close(1);
        return at(2000);
    }

    private void open(Page page, boolean covered) {
        stage.ui.covered(covered);
        stage.ui.open(page.view.get(), 0);
    }

    private interface Check { void run(Page page, String what) throws IOException; }

    private static void each(GroundTest test, Check check) throws IOException {
        for (boolean bright : new boolean[] {true, false}) for (Page page : Page.values()) {
            test.bright = bright;
            check.run(page, page + (bright ? " by day" : " by night"));
        }
    }

    @Test
    void anInventoryGivesWayWithoutAFlash() throws IOException {
        double[] ground = new double[2], menu = new double[2];
        each(this, (page, what) -> {
            double from = shaded(world());
            open(page, true);
            double first = at(0), to = at(LAST);
            if (page == Page.SETTINGS) menu[bright ? 0 : 1] = to;
            double most = Math.max(from, Math.max(to, menu[bright ? 0 : 1])) + CLOSE;
            assertTrue(first <= most, what + ": the first frame is " + first + ", brighter than the inventory's " + from + ", the page's " + to + " and the menu's " + menu[bright ? 0 : 1]);
            if (page == Page.SETTINGS) ground[bright ? 0 : 1] = first;
            assertEquals(ground[bright ? 0 : 1], first, .1, what + ": the first frame is not the menu's own ground");
            for (int ms = 0; ms < LAST; ms += FRAME) {
                double now = at(ms);
                assertTrue(now <= most && now >= Math.min(first, to) - 3, what + " after " + ms + " ms: " + now + " between " + from + " and " + to);
            }
        });
    }

    @Test
    void onePageGivesWayToAnotherWithoutAFlash() throws IOException {
        for (boolean covered : new boolean[] {false, true}) for (Page next : Page.values()) each(this, (page, what) -> {
            if (page == next) return;
            open(page, covered);
            double from = at(LAST);
            stage.ui.turn(next.view.get());
            double to = at(2 * LAST), most = Math.max(from, to) + CLOSE;
            for (int ms = 0; ms < LAST; ms += FRAME) {
                double now = at(LAST + ms);
                assertTrue(now <= most, what + " to " + next + " after " + ms + " ms: " + now + " between " + from + " and " + to);
            }
        });
    }

    @Test
    void theOpenWorldStillFades() throws IOException {
        each(this, (page, what) -> {
            double world = world();
            open(page, false);
            assertEquals(world, at(0), .01, what);
            double soon = at(FRAME), to = at(LAST);
            assertTrue(Math.abs(soon - world) < Math.abs(to - world) / 2, what + ": " + world + ", " + soon + ", " + to);
        });
    }
}
