package odyssey.ui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class StreakTest {
    private static final long MS = 1_000_000L;
    private final Streak streak = new Streak();

    @Test
    void oneFailureNowAndThenNeverLasts() {
        for (long at = -5000; at < 60_000; at += 1500) {
            assertTrue(streak.starts(at * MS), "each one is told");
            assertFalse(streak.lasts());
        }
    }

    @Test
    void aSteadyFailureLastsAfterASecondAndIsToldOnce() {
        assertTrue(streak.starts(0));
        for (long at = 16; at <= 1000; at += 16) {
            assertFalse(streak.starts(at * MS));
            assertFalse(streak.lasts(), "after " + at + " ms");
        }
        assertFalse(streak.starts(1008 * MS));
        assertTrue(streak.lasts());
        assertTrue(streak.starts(9000 * MS));
        assertFalse(streak.lasts(), "a later one starts again");
    }
}
