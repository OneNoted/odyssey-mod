package odyssey.level;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import odyssey.hud.Box;
import odyssey.hud.Spot;
import org.junit.jupiter.api.Test;

final class CornerTest {
    private static final int WIDE = 480, TALL = 270;
    private static final Spot OLD = new Spot(2, false, 424, 3, 1, true), HOME = new Spot(2, false, WIDE - 3, 3, 1, true);
    private final List<String> heard = new ArrayList<>(), texts = new ArrayList<>();
    private final List<int[]> words = new ArrayList<>();
    private final Dots dots = new Dots();
    private final Corner corner = new Corner(0xFF4F7DF3, 0xFFC4D7FF, (sound, share) -> {
        if (sound != Corner.Sound.RISE) heard.add(sound + " " + Math.round(share * 100));
    });
    private final Corner.Letters letters = new Corner.Letters() {
        @Override
        public int width(String text) { return text.length() * 6; }

        @Override
        public void text(String text, int x, int y, int color, float seen) { put(text, x, y, 1, seen); }

        @Override
        public void large(String text, int x, int y, int color, float seen) { put(text, x, y, 2, seen); }

        private void put(String text, int x, int y, int scale, float seen) {
            if (seen < .03f || text.isEmpty()) return;
            texts.add(text);
            words.add(new int[] {x, width(text) * scale, y, 7 * scale});
        }
    };

    private void frame(float now) { frame(now, HOME, true); }

    private void frame(float now, Spot spot, boolean may) {
        texts.clear();
        words.clear();
        corner.tick(now, may);
        corner.paint(dots.clear(), letters, now, WIDE, TALL, spot, true);
    }

    private void play(float from, float to) { for (float now = from; now <= to; now += 1 / 60f) frame(now); }

    @Test
    void manyStepsBecomeOneCometAndOneNumber() {
        for (int i = 1; i <= 5; i++) corner.progress("e", "raid", "A hundred boat races", 1, 73 + i, 100);
        play(0, .3f);
        assertEquals(1, corner.fall().flying());
        corner.progress("e", "raid", "A hundred boat races", 1, 79, 100);
        play(.3f, 1.3f);
        assertEquals(List.of("HIT 79"), heard);
        assertTrue(texts.containsAll(List.of("+6", "79 / 100")), texts.toString());
        corner.progress("e", "raid", "A hundred boat races", 2, 81, 100);
        play(1.3f, 2.5f);
        assertEquals(List.of("HIT 79", "HIT 81"), heard);
        assertEquals(1, corner.rows().size());
        assertTrue(texts.containsAll(List.of("+2", "81 / 100")), texts.toString());
        play(2.5f, 7);
        assertTrue(corner.isEmpty());
    }

    private long shown() { return texts.stream().filter(text -> text.startsWith("+")).mapToLong(text -> Long.parseLong(text.substring(1).replace(",", ""))).max().orElse(0); }

    @Test
    void theNumberNeverRunsAheadOfTheCrystals() {
        for (int amount : new int[] {1, 3, 7, 40, 1_234}) {
            corner.clear();
            heard.clear();
            corner.pop(null, Sign.SHARD, "Boat race", "", amount);
            long before = 0;
            for (float now = 0; now < 2.4f; now += 1 / 60f) {
                frame(now);
                int landed = 0;
                for (int i = 0; i < corner.fall().flying(); i++) if (corner.fall().comet(i)[6] > 0) landed++;
                long most = (long) amount * heard.size() / Math.min(amount, 7);
                assertEquals(most, shown(), "at " + now);
                assertTrue(shown() >= before && landed <= heard.size());
                before = shown();
            }
            assertEquals(amount, shown());
            assertEquals(Math.min(amount, 7), heard.size());
            assertEquals("LAST 100", heard.getLast());
        }
    }

    @Test
    void aFinishedCardPaysInItsOwnRowAfterTheHit() {
        corner.progress("d", "raid", "Two guild raids", 1, 2, 2);
        corner.card("d", "Two guild raids", 20, true);
        play(0, 1.2f);
        assertEquals(List.of("DONE 100"), heard);
        assertTrue(texts.contains("2 / 2"), texts.toString());
        play(1.2f, 3);
        assertEquals("LAST 100", heard.getLast());
        assertEquals(List.of("Two guild raids", "+20"), texts);
        corner.card("x", "One cave", 0, true);
        corner.card("y", "Unwanted", 20, false);
        play(3, 3.4f);
        assertEquals(2, corner.rows().size());
        assertTrue(texts.contains("One cave") && !texts.contains("Unwanted"));
    }

    @Test
    void equalPaymentsAddUpAlsoWhileTheyFall() {
        for (int i = 0; i < 3; i++) corner.pop(null, Sign.SHARD, "Boat race", "", 20);
        play(0, .5f);
        corner.pop(null, Sign.SHARD, "Boat race", "", 7);
        play(.5f, 4);
        assertEquals(1, corner.rows().size());
        assertEquals(67, shown());
        assertEquals(2, heard.stream().filter("LAST 100"::equals).count());
    }

    private void nothingFlies(float from, float to) {
        for (float now = from; now < to; now += 1 / 60f) {
            frame(now);
            assertEquals(0, corner.fall().flying(), "something flew at " + now);
        }
    }

    @Test
    void withoutMotionTheResultIsSimplyThere() {
        corner.ways(true, false, false, 5);
        corner.progress("d", "raid", "Two guild raids", 1, 1, 2);
        corner.pop(null, Sign.SHARD, "Boat race", "", 40);
        frame(0);
        assertTrue(texts.containsAll(List.of("+40", "1 / 2")), texts.toString());
        assertEquals(1, corner.fall().seen());
        nothingFlies(0, 2);
        play(2, 4.9f);
        assertTrue(corner.showing(), "nothing announced it, so it stands as long as the player chose");
        play(4.9f, 5.8f);
        assertTrue(corner.isEmpty());
    }

    private static Spot free(Spot from, int wide, int tall, Box... taken) { return Corner.place(List.of(taken), from, 427, 240, new Box(0, 0, wide, tall)); }

    @Test
    void hiddenRewardsMakeNoSoundAndLeaveNothingBehind() {
        corner.pop(null, Sign.SHARD, "Boat race", "", 40);
        corner.progress("d", "raid", "Two guild raids", 1, 1, 2);
        for (float now = 0; now < 2; now += 1 / 60f) corner.tick(now, true, false);
        assertTrue(heard.isEmpty() && corner.isEmpty(), heard.toString());
        corner.tick(2, true, true);
        assertTrue(heard.isEmpty() && !corner.showing(), "what came while it was hidden doesn't come back");
    }
}
