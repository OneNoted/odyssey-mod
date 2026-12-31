package odyssey;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.management.ThreadMXBean;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;
import odyssey.preview.Preview.Stage;
import odyssey.settings.Settings;
import odyssey.ui.Key;
import odyssey.ui.Motion;
import odyssey.ui.Node;
import odyssey.ui.Quads;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

final class UiTest {
    @AfterEach
    void defaults() { Settings.all().forEach(UiTest::reset); }

    private static <T> void reset(odyssey.settings.Setting<T> setting) { setting.set(setting.fallback); }

    private static Stage stage(boolean still) { return new Stage(Screen.letters(), 2, Screen.MAIN, Screen.ACCENT, still); }

    @Test
    void channelChangesOnlyRebuildTheOverlayWhenNeeded() {
        var stage = stage(false);
        var view = new odyssey.chat.ChannelView();
        var suggestions = List.of(new odyssey.chat.Pings.Match("@def", "Defense"), new odyssey.chat.Pings.Match("@dock", "Dock"));
        stage.ui.calm();
        stage.ui.open(view, 0);
        view.show(true, odyssey.chat.Channel.Status.MEMBER, suggestions, 0, 480, 270, 2, 478, 256, 4, 470);
        stage.frame(.1f);
        assertFalse(view.stale());
        int count = stage.ui.quads.count();
        assertTrue(count > 10);
        view.show(true, odyssey.chat.Channel.Status.MEMBER, suggestions, 0, 480, 270, 2, 478, 256, 4, 470);
        assertFalse(view.stale());
        view.show(true, odyssey.chat.Channel.Status.MEMBER, suggestions, 1, 480, 270, 2, 478, 256, 4, 470);
        assertTrue(view.stale());
        stage.frame(.2f);
        view.show(true, odyssey.chat.Channel.Status.OFFLINE, List.of(), 0, 480, 270, 2, 478, 256, 4, 0);
        stage.frame(.3f);
        assertTrue(stage.ui.quads.count() > 50);
    }

    @Test
    void tabVisitsEveryControlOnceInReadingOrderAndComesBack() {
        Stage stage = stage(true);
        List<String> visited = new ArrayList<>();
        for (int i = 0; i < 16; i++) {
            stage.keys(Key.TAB);
            visited.add(stage.ui.spoken()[0]);
        }
        assertEquals(List.of("Settings, selected", "Search", "Chat", "Pings, selected", "HUD", "World", "Items", "Looks", "Updates", "My name, on", "Roles, on", "Play", "Sound, Two bells", "Volume, 60%", "Quiet hours, off", "Settings, selected"), visited);
        stage.ui.key(Key.TAB, true, false);
        stage.frame(.5f);
        assertArrayEquals(new String[] {"Quiet hours, off", "Switch", "15 of 15", "23:00 to 08:00"}, stage.ui.spoken());
    }

    @Test
    void escapeClosesTheMenuThenTheSearchThenTheScreen() {
        Stage stage = stage(true);
        stage.ui.type("so");
        stage.frame(.5f);
        stage.click(400, 74);
        assertEquals("Two bells, selected", menu(stage));
        stage.keys(Key.ESCAPE);
        assertEquals("Sound, Two bells", stage.ui.spoken()[0]);
        assertFalse(stage.closed);
        stage.keys(Key.ESCAPE);
        assertFalse(stage.closed);
        stage.keys(Key.ESCAPE);
        assertTrue(stage.closed);
    }

    private static String menu(Stage stage) {
        stage.keys(Key.HOME);
        return stage.ui.spoken()[0];
    }

    @Test
    void theFieldEditsLikeEveryOtherField() {
        Stage stage = stage(true);
        stage.ui.type("quiet hours");
        stage.frame(.5f);
        stage.ui.key(Key.LEFT, true, true);
        stage.ui.key(Key.CUT, false, false);
        assertEquals("hours", stage.clipboard());
        stage.keys(Key.HOME);
        stage.ui.key(Key.PASTE, false, false);
        stage.ui.type("\n§é漢");
        stage.frame(.5f);
        assertEquals("Search, hoursé漢quiet ", stage.ui.spoken()[0]);
        stage.keys(Key.BACKSPACE, Key.BACKSPACE, Key.DELETE);
        assertEquals("Search, hoursuiet ", stage.ui.spoken()[0]);
        stage.ui.draft("ni", 2);
        stage.keys(Key.ESCAPE);
        assertFalse(stage.closed);
        stage.ui.type("你");
        stage.frame(.5f);
        assertEquals("Search, hours你uiet ", stage.ui.spoken()[0]);
    }

    @Test
    void aMovingScreenAllocatesNothing() {
        Stage stage = stage(false);
        ThreadMXBean threads = (ThreadMXBean) ManagementFactory.getThreadMXBean();
        for (int i = 0; i < 20000; i++) stage.frame(1 + i * 1e-6f);
        long before = threads.getCurrentThreadAllocatedBytes();
        for (int i = 0; i < 10000; i++) stage.frame(1 + i * 1e-6f);
        assertEquals(0, (threads.getCurrentThreadAllocatedBytes() - before) / 10000);
    }

    private static void flip(Stage stage, float now) {
        Settings.ROLE_PING.set(!Settings.ROLE_PING.get());
        stage.ui.invalidate();
        stage.frame(now);
    }

    @Test
    void reducedMotionPutsEverythingInPlaceAtOnce() {
        Stage stage = stage(true);
        flip(stage, 1);
        for (int i = 0; i < stage.ui.quads.count(); i++) assertEquals(0, stage.ui.quads.data().getInt(i * Quads.BYTES + 20) & 15, "quad " + i + " moves");
        stage.ui.close(1);
        assertTrue(stage.ui.gone(1));
    }

    private static Stage list(int rows, List<String> pressed) {
        Stage stage = stage(true);
        stage.ui.open(new odyssey.ui.Ui.View() {
            @Override
            public String title() { return "List"; }

            @Override
            public Node build(odyssey.ui.Ui ui) {
                Node list = Node.column().size(448, 100).gap(2).scroll();
                for (int i = 0; i < rows; i++) {
                    String name = "Row " + i;
                    list.with(Node.stack().size(200, 24).key(name).act(() -> pressed.add(name)).says(name, "Row", "", "").paint(p -> p.box(0, 0, 200, 24)));
                }
                return Node.stack(list.at(0, 40)).size(448, 248);
            }
        }, 0);
        stage.frame(0);
        return stage;
    }

    @Test
    void aLongListScrollsStopsAtItsEndsAndFollowsTheKeyboard() {
        List<String> pressed = new ArrayList<>();
        Stage stage = list(20, pressed);
        stage.click(50, 45);
        stage.ui.wheel(-2);
        stage.click(50, 45);
        stage.ui.wheel(-1000);
        assertEquals((20 * 26 - 2 - 100) * 2, stage.ui.scrolled());
        stage.click(50, 135);
        stage.click(50, 145);
        assertEquals(List.of("Row 0", "Row 2", "Row 19"), pressed, "the last click is below the list");
        stage.ui.wheel(1000);
        assertEquals(0, stage.ui.scrolled());
        for (int i = 0; i < 5; i++) stage.keys(Key.DOWN);
        assertTrue(stage.ui.spoken()[0].startsWith("Row"));
        stage.keys(Key.END);
        assertEquals((20 * 26 - 2 - 100) * 2, stage.ui.scrolled(), "focus moves into view");
        stage.keys(Key.HOME);
        assertEquals(0, stage.ui.scrolled());
        assertEquals(0, list(3, pressed).ui.scrolled());
    }

    @Test
    void selectedTextIsStillDrawn() {
        Stage stage = stage(true);
        stage.ui.type("sound");
        stage.frame(.5f);
        int glyphs = glyphs(stage);
        stage.ui.key(Key.ALL, false, false);
        stage.frame(.6f);
        assertEquals(glyphs, glyphs(stage));
        stage.ui.key(Key.LEFT, true, false);
        stage.ui.draft("ni", 1);
        stage.frame(.7f);
        stage.ui.type("x");
        stage.frame(.8f);
        assertTrue(stage.ui.spoken()[0].startsWith("Search, x"), stage.ui.spoken()[0]);
    }

    private static int glyphs(Stage stage) {
        int found = 0;
        for (int i = 0; i < stage.ui.quads.count(); i++) if ((stage.ui.quads.flags(i) & 7) == Quads.GLYPH) found++;
        return found;
    }

    @Test
    void anInputMethodStartsTheSearchLikeTypingDoes() {
        Stage stage = stage(true);
        stage.ui.draft("", 0);
        stage.frame(.5f);
        assertEquals("Settings", stage.ui.spoken()[0]);
        stage.ui.draft("ni", 2);
        stage.frame(.5f);
        assertEquals("Search", stage.ui.spoken()[0]);
        stage.ui.type("你");
        stage.frame(.5f);
        assertEquals("Search, 你", stage.ui.spoken()[0]);
    }

    @Test
    void openingAgainAfterTheClockRestartedIsVisible() {
        Stage stage = stage(false);
        stage.frame(9);
        stage.ui.close(9);
        assertTrue(stage.ui.gone(9.5f));
        stage.ui.open(new odyssey.settings.SettingsView(() -> {}), 0);
        stage.frame(1);
        assertTrue(stage.ui.frame().getInt(4) >> 16 == Short.MIN_VALUE, "still marked as closing");
    }

    @Test
    void backFromAShorterListLandsWhereYouWere() {
        Stage stage = stage(true);
        stage.lookup("", 70, 105);
        for (int i = 0; i < 3; i++) stage.ui.wheel(-1);
        stage.frame(1);
        int was = stage.ui.scrolling();
        assertTrue(was > 100, "scrolled by " + was);
        for (int i = 0; i < 20 && !stage.ui.spoken()[0].equals("Rivals"); i++) stage.keys(Key.TAB);
        assertEquals("Rivals", stage.ui.spoken()[0]);
        stage.keys(Key.ENTER);
        assertEquals(0, stage.ui.scrolling(), "the short list starts at its top");
        stage.keys(Key.ESCAPE);
        stage.frame(2);
        assertEquals(was, stage.ui.scrolling());
    }

    @Test
    void aPageThatDoesNotFitAsksForALargerWindow() throws java.io.IOException {
        Stage stage = new Stage(Screen.letters(), 1, Screen.MAIN, Screen.ACCENT, true, 320, 240);
        stage.frame(1);
        Quads q = stage.ui.quads;
        assertEquals(320 - q.left(0) - q.width(0), q.left(0), 1, "centred across");
        assertEquals(240 - q.top(0) - q.height(0), q.top(0), 1, "and down");
        odyssey.preview.Gl.png(java.nio.file.Path.of("build/cramped.png"), Screen.gl().draw(stage.ui, 320, 240, true), 320, 240);
        stage.ui.type("so");
        stage.keys(Key.TAB, Key.ENTER);
        assertFalse(stage.closed);
        stage.keys(Key.ESCAPE);
        assertTrue(stage.closed);
    }

    @Test
    void aRestingPointerWaitsUntilTheMouseReallyMoves() {
        Stage stage = new Stage(Screen.letters(), 2, Screen.MAIN, Screen.ACCENT, true);
        stage.lookup("", 60, 90);
        int over = stage.ui.cell();
        assertTrue(over > 0, "the pointer is on an item");
        stage.ui.type("a");
        stage.frame(1);
        assertTrue(stage.ui.cell() >= 0, "typing chooses nothing");
        for (int i = 0; i < 30; i++) stage.keys(Key.DOWN);
        assertTrue(stage.ui.scrolling() > 0);
        assertEquals(-1, stage.ui.cell(), "the list moved, the mouse did not");
        stage.ui.point(stage.ui.pointerX() * 2, stage.ui.pointerY() * 2);
        assertEquals(-1, stage.ui.cell(), "the same place is no move");
        stage.ui.wheel(1);
        assertTrue(stage.ui.cell() >= 0, "the wheel is the mouse");
        stage.keys(Key.DOWN);
        assertEquals(-1, stage.ui.cell());
        stage.ui.press();
        assertTrue(stage.ui.cell() >= 0, "so is a click");
        stage.ui.release();
        stage.keys(Key.DOWN);
        stage.point(61, 90);
        assertTrue(stage.ui.cell() >= 0, "and a move");
    }
}
