package odyssey;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import odyssey.preview.Preview.Stage;
import odyssey.settings.Settings;
import odyssey.ui.Key;
import odyssey.ui.Node;
import odyssey.ui.Quads;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

final class UiTest {
    @AfterEach
    void defaults() { Settings.all().forEach(UiTest::reset); }

    private static <T> void reset(odyssey.settings.Setting<T> setting) { setting.set(setting.fallback); }

    private static Stage stage(boolean still) { return Screen.stage(2, still); }

    @Test
    void tabVisitsEveryControlOnceInReadingOrderAndComesBack() {
        Stage stage = stage(true);
        List<String> visited = new ArrayList<>();
        for (int i = 0; i < 17; i++) {
            stage.keys(Key.TAB);
            visited.add(stage.ui.spoken()[0]);
        }
        assertEquals(List.of("Settings, selected", "Search", "Report a bug", "Chat", "Pings, open", "My name, on", "Roles, on", "Play", "Sound, Two bells", "Volume, 60%", "Quiet hours, off", "HUD", "World", "Items", "Looks", "Updates", "Settings, selected"), visited);
        stage.ui.key(Key.TAB, true, false);
        stage.frame(.5f);
        assertArrayEquals(new String[] {"Updates", "Group", "16 of 16", ""}, stage.ui.spoken());
    }

    @Test
    void escapeClosesTheMenuThenTheSearchThenTheScreen() {
        Stage stage = stage(true);
        stage.ui.type("so");
        stage.frame(.5f);
        stage.press("Sound");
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
    void whatMovesOrRestsAllocatesNothing() {
        Stage moving = stage(false), hud = stage(false), sidebar = stage(false).sidebar("bow");
        Screen.allocatesNothing(i -> moving.frame(1 + i * 1e-6f));
        hud.hud(false);
        hud.frame(1);
        Screen.allocatesNothing(i -> assertFalse(hud.ui.frame(1 + i * 1e-6f, 960, 540, 2, false, false)));
        Screen.allocatesNothing(i -> sidebar.frame(3 + i * .001f));
    }

    private static void flip(Stage stage, float now) {
        Settings.ROLE_PING.set(!Settings.ROLE_PING.get());
        stage.ui.invalidate();
        stage.frame(now);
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
    void aPageThatDoesNotFitAsksForALargerWindow() throws java.io.IOException {
        Stage stage = Screen.stage(1, true, 320, 240);
        stage.frame(1);
        int[] at = odyssey.ui.Spans.of(stage.ui, "cramped");
        assertEquals(320 - at[0] - at[2], at[0], 1, "centred across");
        assertEquals(240 - at[1] - at[3], at[1], 1, "and down");
        odyssey.preview.Gl.png(java.nio.file.Path.of("build/cramped.png"), Screen.gl().draw(stage.ui, 320, 240, true), 320, 240);
        stage.ui.type("so");
        stage.keys(Key.TAB, Key.ENTER);
        assertFalse(stage.closed);
        stage.keys(Key.ESCAPE);
        assertTrue(stage.closed);
    }
}
