package odyssey.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import odyssey.Screen;
import odyssey.preview.Preview;
import org.junit.jupiter.api.Test;

final class PatienceTest {
    private long now = 1;
    private final Patience patience = new Patience(() -> now);

    @Test
    void itStaysPoliteTwiceAndCalmsDownLater() {
        assertNull(patience.button("Too expensive", "buy"));
        assertNull(patience.button("Too expensive", "buy"));
        assertEquals("still too expensive", patience.button("Too expensive", "buy"));
        assertNull(patience.button("Too expensive", "another"));
        for (int i = 0; i < 40; i++) patience.button("Too expensive", "buy");
        assertEquals("legal says do a raid", patience.button("Too expensive", "buy"));
        now += 600_001;
        assertNull(patience.button("Too expensive", "buy"));
    }

    @Test
    void aSettingKeepsSayingWhatItTakes() {
        for (int i = 0; i < 2; i++) assertEquals("It's either on or off", patience.remind("value", "It's either on or off"));
        assertEquals("still not it. It's either on or off", patience.remind("value", "It's either on or off"));
        for (int i = 0; i < 9; i++) assertEquals("That didn't send", patience.answer("future_code", "That didn't send"));
        assertEquals("That didn't send", patience.answer(null, "That didn't send"));
    }

    @Test
    void aLockedButtonNudgesAndTellsItsPage() throws IOException {
        Preview.Stage stage = Screen.stage(2, false);
        List<String> said = new ArrayList<>();
        int[] pressed = {0};
        stage.ui.open(Screen.view(ui -> Node.stack(new Parts(ui).button("Buy", null, Parts.Kind.MAIN, () -> pressed[0]++).lock("Too expensive", said::add).at(20, 40)).size(200, 90)), 0);
        for (int i = 0; i < 3; i++) stage.press("Buy");
        assertEquals(Arrays.asList(null, null, "still too expensive"), said);
        assertEquals(0, pressed[0]);
        assertEquals(1, Integer.signum(nudge(stage)));
        stage.press("Buy");
        assertEquals(-1, Integer.signum(nudge(stage)));
    }

    private static int nudge(Preview.Stage stage) {
        Quads q = stage.ui.quads;
        for (int i = 0; i < q.count(); i++) {
            int moved = (short) q.data().getInt(i * Quads.BYTES + Quads.MOVE);
            if (moved != 0) return moved;
        }
        return 0;
    }

    @Test
    void theShopsLinesFitBesideTheShelf() throws IOException {
        Preview.Stage stage = Screen.stage(2, true);
        for (String line : Patience.LINES.get("Too expensive")) assertTrue(stage.ui.type().width(line, false) <= 132, line);
    }
}
