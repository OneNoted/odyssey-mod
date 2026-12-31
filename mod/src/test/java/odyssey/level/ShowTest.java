package odyssey.level;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import odyssey.hud.Box;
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

    @Test
    void theMountainAppearsWithTheFlashAndIsGoneBeforeDaylight() {
        Show show = sized(Show.level(20, false));
        assertEquals(0, show.scale(.94f));
        assertEquals(.12f, show.scale(.951f), .02f);
        assertEquals(1, show.scale(2), "Whole dots while it stands still");
        assertEquals(1, show.scale(5.9f));
        assertTrue(show.scale(6.5f) < .2f);
        assertEquals(6.9f, show.length(), .001f);
    }

    @ParameterizedTest
    @CsvSource({"640,360", "854,480", "1280,720", "1920,1080", "2560,1440", "3440,1440", "3840,2160", "5120,2880"})
    void theMountainAndItsWordsLieInsideTheNight(int width, int height) {
        Show show = Show.level(50, false);
        show.size(width, height);
        assertEquals(0, show.dot() % Show.shrink(height));
        assertEquals(width / 2, show.x());
        assertTrue(show.y() - 48 * show.dot() >= 0, "The summit is on the screen");
        assertTrue(show.y() + (Show.WORDS + 18) * show.dot() < height * .45f, "The words are where the night is dense");
    }

    @Test
    void theHudKnowsWhereTheNightIsDense() throws IOException {
        String shader = Files.readString(Path.of("src/main/resources/assets/brand/shaders/sky.fsh"));
        assertTrue(shader.contains("EDGE = vec2(.57, .80), CURVE = vec2(2.3, 2.1)"), "the same dome as in the shader");
        assertEquals(List.of(.57f, .80f, 2.3f, 2.1f), List.of(Show.WIDE, Show.DEEP, Show.ACROSS, Show.DOWN));
        Show show = sized(Show.level(20, false));
        List<Box> night = show.night(0);
        for (int x = 0; x < 1920; x += 8) for (int y = 0; y < 1080; y += 8) {
            int atX = x, atY = y;
            double far = Math.pow(Math.pow(Math.abs(x / 1920. - .5) / .57, 2.3) + Math.pow(y / 1080. / .8, 2.1), 1 / 2.3);
            boolean inside = night.stream().anyMatch(box -> atX >= box.x() && atX < box.right() && atY >= box.y() && atY < box.bottom());
            if (Math.abs(far - Show.INSIDE) > .04) assertEquals(far < Show.INSIDE, inside, "at " + x + ", " + y);
        }
        assertFalse(show.night(5.9f).isEmpty());
        assertTrue(show.night(6.5f).isEmpty(), "it comes back while the night closes");
        Show still = sized(Show.level(20, true));
        assertFalse(still.night(still.length() - .1f).isEmpty(), "without motion the words stand until the end");
        assertTrue(still.night(still.length()).isEmpty());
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
    void everyMountainIsCentredBetweenItsOutlineAndItsSummit() throws Exception {
        ByteBuffer sheet;
        try (var in = ShowTest.class.getResourceAsStream("/assets/brand/peaks.png")) { sheet = Peaks.read(in); }
        for (int tier = 0; tier < 6; tier++) {
            int left = 144, right = 0, top = 96, bottom = 0, first = 0, last = 0;
            for (int y = 0; y < 96; y++) for (int x = 0; x < 144; x++) if ((sheet.get(((tier / 3 * 96 + y) * Peaks.WIDE + tier % 3 * 144 + x) * 4 + 1) & 255) > 76) {
                left = Math.min(left, x);
                right = Math.max(right, x + 1);
                if (y < top) first = x;
                if (y <= top) last = x + 1;
                top = Math.min(top, y);
                bottom = Math.max(bottom, y + 1);
            }
            assertEquals(72, ((left + right) / 2f + (first + last) / 2f) / 2, 1, "mountain " + tier);
            assertEquals(Peaks.ACROSS[tier], right - left);
            assertEquals(Peaks.HIGH[tier], bottom - top);
            if (tier > 0) assertTrue(Peaks.ACROSS[tier] * Peaks.HIGH[tier] > Peaks.ACROSS[0] * Peaks.HIGH[0], "The first one is the smallest");
        }
    }

    @Test
    void aMountainInTheMenuKeepsWholeDotsWhenItIsLarge() {
        for (int tier = 0; tier < 6; tier++) for (int across = 20; across < 600; across += 7) {
            float scale = Peaks.scale(tier, across);
            assertTrue(scale < 1 || scale == Math.rint(scale));
            assertTrue(scale * Peaks.ACROSS[tier] <= across * 1.18f);
        }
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
        assertEquals("Level 30", waiting.take(false).text());
        assertEquals("Level 31", waiting.take(false).text());
        assertTrue(waiting.isEmpty());
        assertNull(waiting.take(false));
        waiting.again(Show.level(40, false));
        assertEquals(40, waiting.take(false).amount);
        waiting.level(9);
        waiting.level(10);
        assertEquals("Level 10", waiting.take(false).text());
        assertTrue(waiting.isEmpty());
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
}
