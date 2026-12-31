package odyssey.sidebar;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

final class SeenTest {
    private static final long TENTH = 100_000_000L;
    private final Seen seen = new Seen();
    private long now;

    private void frames(int count, boolean hud, boolean list) {
        for (int i = 0; i < count; i++) {
            now += TENTH;
            if (hud) seen.frame();
            if (list) seen.drawn(now);
        }
    }

    @Test
    void aStutterDoesNotHideTheList() {
        assertFalse(seen.lately(now, 0), "never drawn");
        frames(3, true, true);
        assertTrue(seen.lately(now + 80 * TENTH, 0), "it's still on the screen");
        now += 80 * TENTH;
        seen.frame();
        assertTrue(seen.lately(now, 1), "the HUD is drawn before it");
    }

    @Test
    void anotherScreenOverItDoes() {
        frames(3, true, true);
        frames(8, true, false);
        assertFalse(seen.lately(now, 0));
        assertFalse(seen.lately(now, 1));
        frames(1, true, true);
        assertTrue(seen.lately(now, 0));
    }

    @Test
    void withTheHudOffOnlyTheTimeCounts() {
        frames(3, true, true);
        frames(3, false, true);
        assertTrue(seen.lately(now, 0));
        frames(8, false, false);
        assertFalse(seen.lately(now, 0));
    }
}
