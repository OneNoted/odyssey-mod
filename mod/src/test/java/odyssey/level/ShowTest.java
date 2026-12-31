package odyssey.level;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

final class ShowTest {
    private static final float FRAME = 1 / 60f;

    private static Show sized(Show show) {
        show.size(1920, 1080);
        return show;
    }

    @Test
    void whatTheCardGetsFitsItsBuffers() {
        ByteBuffer now = ByteBuffer.allocate(Show.NOW).order(ByteOrder.nativeOrder()), look = ByteBuffer.allocate(Show.LOOK).order(ByteOrder.nativeOrder());
        Show show = sized(Show.level(20, false));
        show.now(now, 1, 1);
        show.look(look, 0xFF4F7DF3, 0xFFC4D7FF, 4, 1);
        assertEquals(Show.NOW, now.remaining());
        assertEquals(Show.LOOK, look.remaining());
        ByteBuffer small = ByteBuffer.allocate(Shelf.LOOK).order(ByteOrder.nativeOrder());
        for (int tier = 0; tier < 6; tier++) {
            var body = new odyssey.ui.Paint.Body(tier, 40, 144, 0);
            Shelf.look(small, body, 0xFF4F7DF3, 0xFFC4D7FF);
            Shelf.now(now, body, 1);
            assertEquals(Shelf.LOOK, small.remaining());
            assertEquals(Show.NOW, now.remaining());
        }
    }

    @Test
    void aLongQueueBecomesOneShowEach() {
        Waiting waiting = new Waiting();
        for (int level : new int[] {19, 20, 30, 31, 12}) waiting.level(level, level);
        Show grand = waiting.take(false);
        assertEquals("Level 30", grand.text());
        assertEquals(112, grand.coins, "nothing earned is left out");
        Show plain = waiting.take(false);
        assertEquals("Level 31", plain.text());
        assertEquals(0, plain.coins);
        assertTrue(waiting.isEmpty());
        assertNull(waiting.take(false));
        waiting.again(Show.level(40, false));
        assertEquals(40, waiting.take(false).amount);
        waiting.level(9, 0);
        waiting.level(10, 0);
        assertEquals("Level 10", waiting.take(false).text());
        assertTrue(waiting.isEmpty());
    }

    @Test
    void everyMomentOfTheContractIsHeard() {
        List<String> heard = new ArrayList<>();
        News.Heard ears = new News.Heard() {
            @Override
            public void level(int level, int coins) { heard.add("level " + level + " +" + coins); }
            @Override
            public void cheer(String person) { heard.add("cheer " + person); }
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
        assertTrue(heard.containsAll(List.of("level 21 +105", "cheer 900000000000000101", "card " + told.text() + " " + told.coins(), "shards 40", "event " + event + ", 20:00", "gift Tansy", "card One cave 0", "progress e10 raid +1 79/100")), heard.toString());
        assertEquals("", News.when(null, ZonedDateTime.now()));
        assertEquals("A gift", News.gift(""));
    }
}
