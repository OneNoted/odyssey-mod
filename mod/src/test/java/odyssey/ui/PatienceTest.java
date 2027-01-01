package odyssey.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import odyssey.Screen;
import odyssey.preview.Preview;
import org.junit.jupiter.api.Test;

final class PatienceTest {
    private long now = 1;
    private final Patience patience = new Patience(() -> now);

    @Test
    void itStaysPoliteTwiceAndCalmsDownLater() {
        assertEquals("Too expensive", patience.button("Too expensive", "buy"));
        assertEquals("Too expensive", patience.button("Too expensive", "buy"));
        assertEquals("still too expensive", patience.button("Too expensive", "buy"));
        assertEquals("Too expensive", patience.button("Too expensive", "another"));
        for (int i = 0; i < 40; i++) patience.button("Too expensive", "buy");
        assertEquals("GO DO A RAID", patience.button("Too expensive", "buy"));
        now += 600_001;
        assertEquals("Too expensive", patience.button("Too expensive", "buy"));
    }

    @Test
    void aSettingKeepsSayingWhatItTakes() {
        for (int i = 0; i < 2; i++) assertEquals("It's either on or off", patience.remind("value", "It's either on or off"));
        assertEquals("still not it. It's either on or off", patience.remind("value", "It's either on or off"));
        for (int i = 0; i < 9; i++) assertEquals("That didn't send", patience.answer("future_code", "That didn't send"));
        assertEquals("That didn't send", patience.answer(null, "That didn't send"));
    }

    @Test
    void aLockedButtonSaysWhyAndEveryLineFits() throws IOException {
        Preview.Stage stage = Screen.stage(2, true);
        int[] pressed = {0};
        stage.ui.open(Screen.view(ui -> Node.stack(new Parts(ui).button("Buy", null, Parts.Kind.MAIN, () -> pressed[0]++).lock("Too expensive").at(20, 40)).size(200, 90)), 0);
        stage.press("Buy");
        assertTrue(shown(stage, "Too expensive"));
        stage.press("Buy").press("Buy");
        assertTrue(shown(stage, "still too expensive"));
        assertEquals(0, pressed[0]);
        for (String lock : new String[] {"Too expensive", "Not connected", "Nothing to undo"})
            for (int i = 0; i < 14; i++) {
                String line = patience.button(lock, "fits");
                assertTrue(stage.ui.type().width(line, false) < 300, line);
            }
    }

    private static boolean shown(Preview.Stage stage, String text) { return Screen.labels(stage, .5f).stream().anyMatch(label -> label.text().equals(text)); }
}
