package odyssey.net;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class AheadTest {
    private static int tests;
    private static String id;

    @org.junit.jupiter.api.BeforeEach void fresh() { id = "ahead-" + tests++ + "-"; }

    private static Model.Me me(long wars, String state) {
        return new Model.Me(1, 0L, 0L, 200L, 0L, null, null, null, List.of(new Model.Quest(id + "d", "daily", "war", "Fight in 2 wars", wars, 2, null, null, null, state, 10, null, true),
            new Model.Quest(id + "g", "guild", "war", "Together", 5, 60, null, 3, null, "open", 40, null)), null);
    }

    private static Model.Moment step(long by, long done) { return new Model.Moment("progress", null, "Fight in 2 wars", null, null, null, null, null, id + "d", "war", by, done, 2L, false, null); }

    private static long done(Wire.News news) { return ((Model.Me) news).quests().getFirst().done(); }

    @Test void aCountThatArrivesWithANewConnectionHidesNoLaterStep() {
        try {
            Model.accept(Ahead.heard(me(0, "open")));
            Ahead.did("war");
            Ahead.join();
            assertEquals(1, done(Ahead.heard(me(1, "open"))));
            assertEquals(step(1, 2), Ahead.heard(step(1, 2)));
        } finally { Model.reset(); }
    }

    @Test void aWarShowsAtOnceAndTheServersLateCountIsNotAddedAgain() throws Exception {
        List<Model.Moment> steps = new ArrayList<>();
        AutoCloseable watching = Model.events(news -> { if (news instanceof Model.Moment moment) steps.add(moment); });
        try {
            Model.accept(Ahead.heard(me(0, "open")));
            Ahead.did("raid");
            assertTrue(steps.isEmpty());
            Ahead.did("war");
            assertEquals(List.of(step(1, 1)), steps);
            assertEquals(1, done(Model.current().me()));
            assertNull(Model.current().me().quests().getFirst().can_swap());
            assertEquals(5, Model.current().me().quests().getLast().done());
            assertEquals(1, done(Ahead.heard(me(0, "open"))));
            assertEquals(1, done(Ahead.heard(me(1, "open"))));
            assertNull(Ahead.heard(step(1, 1)));
            Model.accept(Ahead.heard(me(1, "open")));
            Ahead.did("war");
            Ahead.did("war");
            assertEquals(List.of(step(1, 1), step(1, 2)), steps);
            assertEquals(3, done(Ahead.heard(me(3, "paid"))));
            assertEquals(step(1, 2), Ahead.heard(step(2, 2)));
            assertEquals(step(1, 2), Ahead.heard(step(1, 2)));
        } finally {
            watching.close();
            Model.reset();
        }
    }
}
