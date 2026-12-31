package odyssey;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.management.ThreadMXBean;
import java.lang.management.ManagementFactory;
import odyssey.hud.Hud;
import odyssey.hud.Layout;
import odyssey.preview.Preview.Stage;
import odyssey.ui.Key;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

final class HudTest {
    private static Stage stage(boolean still) { return new Stage(Screen.letters(), 2, Screen.MAIN, Screen.ACCENT, still); }

    private static void drag(Stage stage, double fromX, double fromY, double toX, double toY) {
        stage.point(fromX, fromY);
        stage.ui.press();
        stage.point((fromX + toX) / 2, (fromY + toY) / 2);
        stage.point(toX, toY);
        stage.ui.release();
        stage.frame(.5f);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void draggingMovesAndUndoBringsItBack(boolean still) {
        Stage stage = stage(still);
        Hud hud = stage.hud(true);
        Layout before = hud.layout();
        drag(stage, 60, 20, 60, 100);
        assertNotEquals(before, hud.layout());
        stage.keys(Key.UNDO);
        assertEquals(before, hud.layout());
        stage.keys(Key.REDO);
        assertNotEquals(before, hud.layout());
    }

    @Test
    void theKeyboardPicksMovesHidesAndTheNarratorReadsIt() {
        Stage stage = stage(true);
        Hud hud = stage.hud(true);
        stage.keys(Key.TAB);
        assertTrue(stage.ui.spoken()[0].startsWith("Compass"), "the first stop is an element, not " + stage.ui.spoken()[0]);
        stage.keys(Key.TAB, Key.RIGHT, Key.DOWN);
        assertTrue(stage.ui.spoken()[0].startsWith("Shopping list, 9 dots from the left, 9 dots from the top, size 100%"), stage.ui.spoken()[0]);
        stage.ui.shift(true);
        stage.keys(Key.RIGHT);
        stage.ui.shift(false);
        assertTrue(stage.ui.spoken()[0].contains("19 dots from the left"), stage.ui.spoken()[0]);
        Layout before = hud.layout();
        stage.keys(Key.DELETE);
        assertNotEquals(before, hud.layout());
        assertFalse(stage.closed);
        stage.keys(Key.ESCAPE);
        assertTrue(stage.closed);
    }

    private static double[] find(Stage stage, String label) {
        for (int y = 3; y < 268; y += 3) for (int x = 3; x < 478; x += 4) {
            stage.point(x, y);
            if (stage.ui.spoken()[0].equals(label) || (label.endsWith(",") || label.endsWith(", size")) && stage.ui.spoken()[0].startsWith(label)) return new double[] {x + 2, y + 2};
        }
        throw new AssertionError(label + " is nowhere");
    }

    private static void click(Stage stage, String label) {
        double[] at = find(stage, label);
        stage.click((int) at[0], (int) at[1]);
        stage.frame(stage.ui.now() + .1f);
    }

    @Test
    void scrollingChangesTheSizeAndSoDoesTheBarBesideIt() {
        Stage stage = stage(true);
        Hud hud = stage.hud(true);
        stage.point(60, 20);
        stage.ui.wheel(1);
        stage.frame(.5f);
        assertTrue(stage.ui.spoken()[0].contains("size 150%"), stage.ui.spoken()[0]);
        click(stage, "Smaller");
        stage.point(60, 20);
        assertTrue(stage.ui.spoken()[0].contains("size 100%"), stage.ui.spoken()[0]);
        Layout before = hud.layout();
        click(stage, "Hide");
        assertNotEquals(before, hud.layout());
        click(stage, "Undo");
        assertEquals(before, hud.layout());
        assertFalse(stage.closed);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 4, 5, 6})
    void theHandleGoesInWholePixelsAndResetGoesBackToTheFontsDot(int dot) {
        Stage stage = new Stage(Screen.letters(), dot, Screen.MAIN, Screen.ACCENT, true);
        stage.hud(true);
        stage.point(60, 20);
        stage.ui.press();
        stage.ui.release();
        stage.frame(.5f);
        java.util.Set<String> seen = new java.util.TreeSet<>();
        double[] at = find(stage, "Shopping list, size");
        stage.point(at[0], at[1]);
        stage.ui.press();
        for (int step = -80; step <= 160; step += 2) {
            stage.point(at[0] + step, at[1] + step / 2.0);
            seen.add(String.format("%03d", percent(stage)));
        }
        java.util.Set<String> wanted = new java.util.TreeSet<>();
        for (int unit = (dot + 1) / 2; unit <= dot * 2; unit++) wanted.add(String.format("%03d", Math.round(100f * unit / dot)));
        assertEquals(wanted, seen);
        stage.ui.release();
        stage.frame(.6f);
        stage.point(60, 20);
        assertEquals(200, percent(stage));
        click(stage, "Reset");
        stage.point(60, 20);
        assertTrue(stage.ui.spoken()[0].contains("size 100%"), stage.ui.spoken()[0]);
    }

    private static int percent(Stage stage) { return Integer.parseInt(stage.ui.spoken()[0].replaceAll(".* (\\d+)%.*", "$1")); }

    @Test
    void theBarNeverCoversAnotherElement() {
        Stage stage = stage(true);
        stage.hud(true);
        for (String name : new String[] {"Shopping list", "Compass", "Notices"}) {
            double[] at = find(stage, name + ",");
            stage.point(at[0], at[1]);
            stage.ui.press();
            stage.ui.release();
            stage.frame(stage.ui.now() + .1f);
            for (String other : new String[] {"Shopping list", "Compass", "Notices"}) assertEquals(1, area(stage, other), .03, name + "'s bar covers " + other);
        }
    }

    private static double area(Stage stage, String name) {
        int[] seen = new int[4];
        int hits = 0;
        seen[0] = seen[1] = 999;
        for (int y = -9; y < 258; y += 2) for (int x = -15; x < 463; x += 2) {
            stage.point(x, y);
            if (!stage.ui.spoken()[0].startsWith(name + ",") || stage.ui.spoken()[1].equals("Handle")) continue;
            hits++;
            seen = new int[] {Math.min(seen[0], x), Math.min(seen[1], y), Math.max(seen[2], x + 2), Math.max(seen[3], y + 2)};
        }
        return hits * 4.0 / ((seen[2] - seen[0]) * (seen[3] - seen[1]));
    }

    @Test
    void aHiddenElementIsAddedByAClickOrDraggedOutOfTheList() {
        Stage stage = stage(true);
        Hud hud = stage.hud(true);
        Layout before = hud.layout();
        click(stage, "Add an element");
        click(stage, "Nearby territories");
        assertNotEquals(before, hud.layout());
        stage.keys(Key.UNDO);
        click(stage, "Add an element");
        double[] at = find(stage, "Nearby territories");
        drag(stage, at[0], at[1], 240, 110);
        assertNotEquals(before, hud.layout());
        stage.point(240, 110);
        assertTrue(stage.ui.spoken()[0].startsWith("Nearby territories,"), stage.ui.spoken()[0]);
    }

    @Test
    void aRightClickOnTheGameChangesTheLayoutAndStartsOver() {
        Stage stage = stage(true);
        Hud hud = stage.hud(true);
        Layout first = hud.layout();
        drag(stage, 60, 20, 60, 100);
        stage.point(400, 200);
        stage.ui.press(true, false);
        stage.ui.release();
        stage.frame(stage.ui.now() + .1f);
        click(stage, "Start over");
        assertEquals(first, hud.layout());
        stage.point(400, 200);
        stage.ui.press(true, false);
        stage.ui.release();
        stage.frame(stage.ui.now() + .1f);
        click(stage, "Layout 3");
        assertEquals(2, hud.slot());
    }

    @Test
    void aDoubleClickOpensTheSettingsOfThatElement() {
        Stage stage = stage(true);
        stage.hud(true);
        stage.point(60, 20);
        stage.ui.press(false, true);
        assertEquals("Finished materials", stage.asked);
    }

    @Test
    void copyAndPasteCarryALayoutToAnotherSlot() {
        Stage stage = stage(true);
        Hud hud = stage.hud(true);
        stage.keys(Key.COPY);
        assertTrue(stage.clipboard().startsWith("hud1:"));
        Layout first = hud.layout();
        stage.ui.type("3");
        stage.frame(.5f);
        assertEquals(2, hud.slot());
        assertNotEquals(first, hud.layout());
        Layout third = hud.layout();
        stage.keys(Key.PASTE);
        assertEquals(first, hud.layout());
        stage.keys(Key.UNDO);
        assertEquals(third, hud.layout(), "one step takes the whole layout back");
    }

    @Test
    void onlyAPageWithItemsKeepsTheirPicturesMoving() {
        Stage stage = stage(true);
        stage.hud(false);
        stage.frame(1);
        assertFalse(stage.ui.sprites(), "the HUD shows no items, so nothing is drawn again for it");
        assertTrue(stage(true).sidebar("").ui.sprites());
    }

    @Test
    void aHudAtRestIsNotPaintedAgainAndAllocatesNothing() {
        Stage stage = stage(false);
        stage.hud(false);
        stage.frame(1);
        ThreadMXBean threads = (ThreadMXBean) ManagementFactory.getThreadMXBean();
        for (int i = 0; i < 20000; i++) stage.frame(1 + i * 1e-6f);
        long before = threads.getCurrentThreadAllocatedBytes();
        for (int i = 0; i < 10000; i++) assertFalse(stage.ui.frame(1 + i * 1e-6f, 960, 540, 2, false, false));
        assertEquals(0, (threads.getCurrentThreadAllocatedBytes() - before) / 10000);
    }
}
