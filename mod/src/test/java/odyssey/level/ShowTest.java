package odyssey.level;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import odyssey.net.Model;
import odyssey.preview.Frames;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

final class ShowTest {
    private static final float FRAME = 1 / 60f;

    private static Show sized(Show show) {
        show.size(1920, 1080);
        return show;
    }

    @ParameterizedTest
    @CsvSource({"1", "7", "20", "40", "999999"})
    void theCountOnlyRisesAndEndsExactly(int amount) {
        Show show = sized(Show.shards(amount, false));
        int last = 0, chimes = 0;
        for (float t = -FRAME; t < 3.3f; t += FRAME) {
            assertTrue(show.count(t) >= last);
            last = show.count(t);
            if (show.ignites(t - FRAME, t)) chimes++;
        }
        assertEquals(amount, last);
        assertEquals(1, chimes);
        assertEquals(20, show.landed(1.72f));
        assertEquals(0, show.landed(.75f));
    }

    @Test
    void theBodyAppearsWithTheFlashAndShrinksBeforeDaylight() {
        Show show = sized(Show.level(20, false));
        assertEquals(0, show.radius(.94f));
        assertEquals(34 * .12f, show.radius(.951f), .5f);
        assertEquals(34, show.radius(5), .2f);
        assertTrue(show.radius(6.5f) < 1);
        assertEquals(6.9f, show.length(), .001f);
    }

    @ParameterizedTest
    @CsvSource({"640,360", "854,480", "1280,720", "1920,1080", "2560,1440", "3440,1440", "3840,2160", "5120,2880"})
    void theBodyNeverLeavesTheScreenAndKeepsWholeDots(int width, int height) {
        for (Show show : new Show[] {Show.level(50, false), Show.shards(20, false)}) {
            show.size(width, height);
            assertEquals(0, show.dot() % Show.shrink(height));
            for (float turn : new float[] {-180, -95, -30, 0, 30, 95, 180}) {
                assertTrue(show.x(turn, .7f) >= Math.min(width * .2f, show.x(0, .7f)) && show.x(turn, .7f) <= width * .8f);
                assertTrue(show.y(turn / 2, .7f) >= Math.min(height * .2f, show.y(0, .7f)) && show.y(turn / 2, .7f) <= height * .8f);
            }
            assertTrue(show.x(10, .7f) < show.x(0, .7f), "Turning right moves the sky left");
            assertTrue(show.y(10, .7f) <= show.y(0, .7f), "Looking down moves the sky up");
        }
    }

    @Test
    void reducedMotionIsOnePictureThatFades() {
        Show show = sized(Show.level(20, true));
        for (float t : new float[] {.3f, 2, 4}) {
            assertEquals(5, show.clock(t));
            assertEquals(1, show.words(t));
        }
        assertEquals(.5f, show.words(.1f), .01f);
        assertEquals(0, show.words(show.length()), .01f);
        assertEquals(2.6f, Show.shards(20, true).clock(1));
        assertEquals(20, Show.shards(20, true).count(0));
    }

    @Test
    void whatTheCardGetsFitsItsBuffers() {
        ByteBuffer now = ByteBuffer.allocate(Show.NOW).order(ByteOrder.nativeOrder()), look = ByteBuffer.allocate(Show.LOOK).order(ByteOrder.nativeOrder());
        Show show = sized(Show.shards(20, false));
        show.now(now, 1, 0, 0, .7f, 1);
        show.look(look, 0xFF4F7DF3, 0xFFC4D7FF, false, 4, 1);
        assertEquals(Show.NOW, now.remaining());
        assertEquals(Show.LOOK, look.remaining());
    }

    @Test
    void anEventIsToldInThePlayersOwnTime() {
        ZonedDateTime now = ZonedDateTime.parse("2026-12-28T12:00:00+01:00[Europe/Stockholm]");
        assertEquals("21:00", News.when("2026-12-28T20:00:00Z", now));
        assertEquals("Tue 00:30", News.when("2026-12-28T23:30:00Z", now));
    }

    @Test
    void aLongQueueBecomesOneShowEach() {
        Waiting waiting = new Waiting();
        for (int level : new int[] {19, 20, 30, 31, 12}) waiting.level(level);
        for (int i = 0; i < 40; i++) waiting.shards(20);
        assertEquals("Level 30", waiting.take(false).text());
        assertEquals("Level 31", waiting.take(false).text());
        assertEquals("+800", waiting.take(false).text());
        assertTrue(waiting.isEmpty());
        assertNull(waiting.take(false));
        waiting.shards(Integer.MAX_VALUE);
        waiting.shards(5);
        waiting.again(Show.shards(7, false));
        assertEquals(Integer.MAX_VALUE, waiting.take(false).amount);
        waiting.level(9);
        waiting.level(10);
        assertEquals("Level 10", waiting.take(false).text());
        assertTrue(waiting.isEmpty());
    }

    @Test
    void whatAGuildSwitchedOffIsMissing() {
        Progress off = Progress.of(new Model.Me(null, null, null, null, null, null, null, null, Map.of()));
        assertNull(off.level());
        assertNull(off.coins());
        assertNull(off.cards());
        assertEquals(1, off.share());
    }

    @Test
    void everyMomentOfTheContractIsHeard() {
        List<String> heard = new ArrayList<>();
        News.Heard ears = new News.Heard() {
            @Override
            public void level(int level) { heard.add("level " + level); }
            @Override
            public void shards(String text, int amount) { heard.add("shards " + amount); }
            @Override
            public void card(String id, String text, int amount) { heard.add("card " + text + " " + amount); }
            @Override
            public void progress(String id, String icon, String text, long by, long done, long goal) { heard.add("progress " + id + " " + icon + " +" + by + " " + done + "/" + goal); }
            @Override
            public void event(String text, String start) { heard.add("event " + text + ", " + News.when(start, ZonedDateTime.parse("2026-12-28T12:00:00Z"))); }
            @Override
            public void gift(String from) { heard.add("gift " + from); }
            @Override
            public void fresh() { heard.add("fresh"); }
        };
        Model.Person giver = new Model.Person("900000000000000102", "Tansy", List.of(), null, 3, Map.of(), false);
        Model.Snapshot now = new Model.Snapshot(null, Map.of(giver.id(), giver), null, 0);
        for (Model.Moment moment : Frames.moments()) News.tell(moment, () -> now, ears);
        News.tell(new Model.Moment("card", null, "One cave", null, null, null, null, null), () -> now, ears);
        News.tell(new Model.Moment("progress", null, "A hundred boat races", null, null, null, null, null, "e10", "raid", 1L, 79L, 100L, true, null), () -> now, ears);
        News.tell(new Model.Moment("progress", null, "Broken", null, null, null, null, null), () -> now, ears);
        News.tell(new Model.Moment("event", null, null, null, "e1", null, null, null), () -> now, ears);
        News.tell(new Model.Moment("comet", null, null, null, null, null, null, null), () -> now, ears);
        heard.removeIf(one -> one.equals("fresh"));
        for (String state : List.of("guest", "guest", "member", "member", "none")) News.tell(new Model.Access(state, state.equals("none") ? null : "7", List.of(), true, null, null, null), () -> now, ears);
        assertEquals(3, heard.stream().filter("fresh"::equals).count(), "a new role starts from nothing, the same one again doesn't");
        Model.Moment told = Frames.moments().stream().filter(moment -> moment.kind().equals("card") && moment.coins() != null).findFirst().orElseThrow();
        String event = Frames.moments().stream().filter(moment -> moment.kind().equals("event")).findFirst().orElseThrow().text();
        assertTrue(heard.containsAll(List.of("level 21", "card " + told.text() + " " + told.coins(), "shards 40", "event " + event + ", 20:00", "gift Tansy", "card One cave 0", "progress e10 raid +1 79/100")), heard.toString());
        assertEquals("", News.when(null, ZonedDateTime.now()));
        assertEquals("A gift", News.gift(""));
    }

    @Test
    void theExampleOfTheContractIsReadCompletely() {
        Progress me = Frames.me();
        assertEquals(21, me.level());
        assertEquals(3850, me.left());
        assertEquals(540, me.coins());
        assertTrue(me.cards().size() >= 2 && me.cards().getLast().paid() && !me.cards().getFirst().paid());
        assertFalse(me.look().isEmpty());
    }
}
