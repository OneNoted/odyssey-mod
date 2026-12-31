package odyssey.level;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import odyssey.hud.Box;
import odyssey.hud.Spot;
import org.junit.jupiter.api.Test;

final class CornerTest {
    private static final int WIDE = 427, TALL = 240;
    private static final int LIT = new odyssey.ui.Theme(0xFF4F7DF3, 0xFFC4D7FF, false).lit;
    private static final Spot HOME = new Spot(2, false, WIDE - 3, 3, 1, true);
    private final List<String> heard = new ArrayList<>(), texts = new ArrayList<>();
    private final List<int[]> words = new ArrayList<>();
    private final Dots under = new Dots(), over = new Dots();
    private final Corner corner = new Corner(0xFF4F7DF3, 0xFFC4D7FF, (pop, share, done) -> heard.add(pop != null ? "pop " + pop : "hit " + Math.round(share * 100) + (done ? " done" : "")));
    private final Corner.Letters letters = new Corner.Letters() {
        @Override
        public int width(String text) { return text.length() * 6; }

        @Override
        public void text(String text, int x, int y, int color, float seen) {
            texts.add(text);
            words.add(new int[] {x, width(text), y});
        }
    };

    private void frame(float now) { frame(now, 0); }

    private void frame(float now, int tier) {
        texts.clear();
        words.clear();
        corner.tick(now, true);
        corner.paint(under.clear(), over.clear(), letters, now, WIDE, TALL, HOME, tier);
    }

    private void play(float from, float to) { for (float now = from; now <= to; now += 1 / 60f) frame(now); }

    @Test
    void manyStepsBecomeOneStrongerCometAndOneNumber() {
        for (int i = 1; i <= 5; i++) corner.progress("e", "raid", "A hundred boat races", 1, 73 + i, 100);
        play(0, .3f);
        corner.progress("e", "raid", "A hundred boat races", 1, 79, 100);
        play(.3f, 1.2f);
        assertEquals(List.of("hit 79"), heard);
        assertTrue(texts.containsAll(List.of("+6", "79 / 100")), texts.toString());
        corner.progress("e", "raid", "A hundred boat races", 2, 81, 100);
        play(1.2f, 2.4f);
        assertEquals(List.of("hit 79", "hit 81"), heard);
        assertEquals(1, corner.rows().size());
        assertTrue(texts.containsAll(List.of("+8", "81 / 100")), texts.toString());
        play(2.4f, 6);
        assertTrue(corner.isEmpty());
    }

    @Test
    void theHitComesInUnderASecondAndAHalf() {
        corner.progress("d", "raid", "Two guild raids", 1, 1, 2);
        play(0, 1.45f);
        assertEquals(List.of("hit 50"), heard);
        assertTrue(over.isEmpty());
        assertTrue(Corner.GATHER + Comet.FLIGHT + Comet.SPARKS < 1.5f);
    }

    @Test
    void aFinishedCardIsToldOnceInItsOwnBar() {
        corner.progress("d", "raid", "Two guild raids", 1, 2, 2);
        corner.card("d", "Two guild raids", 20, true);
        play(0, 1.6f);
        assertEquals(List.of("hit 100 done"), heard);
        assertEquals(List.of("Two guild raids", "+20"), texts);
        corner.card("x", "One cave", 0, true);
        corner.card("y", "Unwanted", 20, false);
        play(1.6f, 1.8f);
        assertEquals(2, corner.rows().size());
        assertTrue(texts.contains("One cave") && !texts.contains("Unwanted"));
    }

    @Test
    void atMostThreeAreThereAndTheRestWaits() {
        for (int i = 0; i < 30; i++) corner.pop(null, Sign.GIFT, "A gift from G" + i, "", 0);
        frame(0);
        assertEquals(Corner.MOST, corner.rows().size());
        assertTrue(corner.waiting() <= 12);
        corner.progress("d", "raid", "Two guild raids", 1, 1, 2);
        play(0, 6);
        assertTrue(corner.rows().getFirst().bar);
        for (int i = 0; i < 3; i++) corner.pop(null, Sign.SHARD, "", "", 20);
        play(6, 60);
        assertTrue(corner.isEmpty());
    }

    @Test
    void equalPaymentsAddUp() {
        for (int i = 0; i < 3; i++) corner.pop(null, Sign.SHARD, "Boat race", "", 20);
        play(0, .2f);
        assertEquals(List.of("Boat race", "+60"), texts);
    }

    @Test
    void theCometNeverTouchesTheCrosshairAndStaysOnScreen() {
        for (int tier = 0; tier < 6; tier++) {
            corner.clear();
            for (int i = 0; i < 9; i++) corner.progress("e" + i % 2, "raid", "A hundred boat races", 1, i + 1, 100);
            for (float now = 100 * tier; now < 100 * tier + 2; now += 1 / 90f) {
                frame(now, tier);
                for (int i = 0; i < over.count(); i++) {
                    int x = over.get(i, 0), y = over.get(i, 1);
                    boolean away = x > WIDE / 2 + 12 || x + over.get(i, 2) < WIDE / 2 - 12 || y > TALL / 2 + 12 || y + over.get(i, 3) < TALL / 2 - 12;
                    assertTrue(away, "tier " + tier + " at " + now + ": " + x + "," + y + " " + over.get(i, 2) + "x" + over.get(i, 3));
                }
            }
        }
    }

    @Test
    void withoutMotionTheResultIsSimplyThere() {
        corner.ways(true, 5);
        corner.progress("d", "raid", "Two guild raids", 1, 1, 2);
        frame(0);
        assertTrue(over.isEmpty());
        assertTrue(texts.containsAll(List.of("+1", "1 / 2")), texts.toString());
        play(0, 2);
        assertTrue(over.isEmpty() && corner.showing());
        play(2, 5);
        assertTrue(corner.isEmpty());
    }

    @Test
    void nothingStartsWhileItMayNot() {
        corner.pop(null, Sign.EVENT, "Boat race", "21:00", 0);
        corner.tick(0, false);
        assertFalse(corner.showing());
        corner.tick(9, true);
        assertTrue(corner.showing());
    }

    @Test
    void brokenNumbersDrawNothingWrong() {
        corner.progress("a", null, "No goal", 1, 1, 0);
        assertTrue(corner.isEmpty());
        corner.progress("b", "unheard of", "Too much", 900, 700, 500);
        corner.progress("c", "guild", "Billions", 184_000_000, 3_100_000_000L, 5_000_000_000L);
        play(0, 1.4f);
        assertTrue(texts.containsAll(List.of("500 / 500", "3.1B / 5B", "+184M")), texts.toString());
    }

    @Test
    void itStepsBelowWhateverIsInTheCorner() {
        assertEquals(16, Corner.below(List.of(new Box(0, 0, 400, 300)), 2000, 2560, 16, 16, 240, 576));
        assertEquals(116, Corner.below(List.of(new Box(2300, 0, 260, 100)), 2000, 2560, 16, 16, 240, 576));
        assertEquals(316, Corner.below(List.of(new Box(2300, 200, 260, 100), new Box(2100, 0, 400, 60)), 2000, 2560, 16, 16, 240, 576));
        assertEquals(-1, Corner.below(List.of(new Box(2300, 0, 260, 500), new Box(2300, 510, 260, 200)), 2000, 2560, 16, 16, 240, 576));
    }

    @Test
    void aLongNameIsCutAndTheNumbersNeverAre() {
        String name = "The very long evening on which everybody races boats around the whole island".concat("!!!!");
        assertEquals(80, name.length());
        corner.progress("e", "guild", name, 61_000_000, 3_100_000_000L, 5_000_000_000L);
        corner.pop(null, Sign.EVENT, name, "Tue 20:00", 0);
        corner.pop(null, Sign.SHARD, name, "", 1_234);
        play(0, 1.3f);
        assertTrue(texts.containsAll(List.of("+61M", "3.1B / 5B", "Tue 20:00", "+1,234")), texts.toString());
        assertEquals(3, texts.stream().filter(text -> text.endsWith("…") && text.length() > 8).count(), texts.toString());
        inside();
        corner.card("e", name, 20, true);
        corner.progress("e", "guild", name, 1_900_000_000L, 5_000_000_000L, 5_000_000_000L);
        for (float now = 1.3f; now < 3.2f; now += 1 / 60f) {
            frame(now);
            inside();
        }
        assertTrue(texts.contains("+20"), texts.toString());
        inside();
    }

    private void inside() {
        assertTrue(under.left() >= WIDE - 3 - Corner.WIDEST, "wider than a toast");
        assertTrue(under.right() <= WIDE);
        for (int[] word : words) assertTrue(word[0] >= under.left() + 6 && word[0] + word[1] <= WIDE - 7, "a word leaves its panel");
        for (int i = 0; i < under.count(); i++) if (under.get(i, 3) == 5 && under.get(i, 2) > 20 && under.get(i, 4) == LIT) for (int[] word : words)
            assertTrue(word[2] + 8 <= under.get(i, 1) || word[2] >= under.get(i, 1) + 5 || word[0] >= under.get(i, 0) + under.get(i, 2), "a number lies on its bar");
        for (int[] one : words) for (int[] two : words) if (one != two && one[2] == two[2]) assertTrue(one[0] + one[1] <= two[0] || two[0] + two[1] <= one[0], "two words touch");
    }

    @Test
    void theBarWaitsForItsCometEveryTime() {
        corner.progress("d", "raid", "Four guild raids", 1, 1, 4);
        play(0, 1.7f);
        assertTrue(texts.containsAll(List.of("+1", "1 / 4")), texts.toString());
        int before = filled();
        corner.progress("d", "raid", "Four guild raids", 1, 2, 4);
        for (float now = 1.7f; now < 1.7f + Corner.GATHER + Comet.FLIGHT - .02f; now += 1 / 60f) {
            frame(now);
            assertEquals(before, filled(), "the bar moved before the hit, at " + now);
            assertTrue(texts.containsAll(List.of("+1", "1 / 4")), texts.toString());
        }
        assertEquals(1, heard.size());
        play(2.4f, 3.6f);
        assertEquals(List.of("hit 25", "hit 50"), heard);
        assertTrue(texts.containsAll(List.of("+2", "2 / 4")) && filled() > before * 3 / 2, texts.toString());
    }

    private int filled() {
        int track = 0, end = 0;
        for (int i = 0; i < under.count(); i++) if (under.get(i, 4) == LIT) track = under.get(i, 0);
        for (int i = 0; i < under.count(); i++) if (under.get(i, 3) == Quests.BAR && under.get(i, 2) == 1) end = under.get(i, 0);
        return end - track;
    }

    @Test
    void aVisibleBarHoldsItsStepWhileAMenuIsOpen() {
        corner.progress("d", "raid", "Four guild raids", 1, 1, 4);
        play(0, 1.5f);
        corner.progress("d", "raid", "Four guild raids", 1, 2, 4);
        for (float now = 1.5f; now < 9; now += 1 / 60f) {
            corner.tick(now, false);
            corner.paint(under.clear(), over.clear(), letters, now, WIDE, TALL, HOME, 0);
            assertTrue(over.isEmpty(), "something flew at " + now);
        }
        assertEquals(List.of("hit 25"), heard);
        play(9, 10);
        assertEquals(List.of("hit 25", "hit 50"), heard);
    }

    @Test
    void aFinishedGoalWithoutAPaymentIsOnlyItsName() {
        corner.progress("e", "raid", "Raids", 1, 10, 10);
        for (float now = 0; now < 3; now += 1 / 60f) {
            frame(now);
            for (int[] one : words) for (int[] two : words) if (one != two)
                assertTrue(one[0] + one[1] <= two[0] || two[0] + two[1] <= one[0] || one[2] + 7 <= two[2] || two[2] + 7 <= one[2], "words on top of each other at " + now + ": " + texts);
        }
        assertEquals(List.of("Raids"), texts);
    }

    @Test
    void theRoomAskedForHoldsEverythingDrawn() {
        for (int i = 0; i < 3; i++) corner.progress("e" + i, "guild", "Guild XP together on a long evening", 61_000_000, 3_100_000_000L, 5_000_000_000L);
        for (float now = 0; now < 2; now += 1 / 60f) {
            frame(now);
            Box size = corner.room(letters), room = new Box(HOME.x() - size.w(), HOME.y(), size.w(), size.h());
            assertTrue(room.h() > 90 && under.top() >= room.y() - 1 && under.bottom() <= room.bottom() && under.left() >= room.x() && under.right() <= room.right() + 1, room + " at " + now);
        }
    }

    private static Spot free(Spot from, int wide, int tall, Box... taken) { return Corner.place(List.of(taken), from, WIDE, TALL, new Box(0, 0, wide, tall)); }

    @Test
    void itGoesBesideWhatIsTooTallToStepBelow() {
        Box board = new Box(367, 20, 60, 145), bosses = new Box(122, 2, 182, 46);
        assertEquals(new Spot(2, false, 424, 51, 1, true), free(HOME, 157, 93, bosses));
        assertEquals(new Spot(2, false, 364, 51, 1, true), free(HOME, 157, 31, board, bosses));
        assertEquals(HOME, free(HOME, 157, 93, new Box(0, 0, 427, 240)));
        assertEquals(HOME, free(HOME, 157, 93, board, bosses), "three bars there would lie on the crosshair");
    }

    @Test
    void everyCornerMakesRoomInItsOwnDirection() {
        Spot left = new Spot(0, false, 3, 3, 1, true), low = new Spot(2, true, 424, 237, 1, true), middle = new Spot(1, false, 213, 3, 1, true);
        assertEquals(new Spot(0, false, 3, 53, 1, true), free(left, 100, 31, new Box(0, 0, 60, 50)));
        assertEquals(new Spot(0, false, 63, 3, 1, true), free(left, 60, 31, new Box(0, 0, 60, 200)));
        assertEquals(new Spot(2, true, 424, 187, 1, true), free(low, 100, 31, new Box(380, 190, 47, 50)));
        assertEquals(new Spot(1, false, 213, 51, 1, true), free(middle, 100, 31, new Box(122, 2, 182, 46)));
    }

    @Test
    void theRowsGrowAwayFromTheirEdge() {
        for (Spot spot : List.of(HOME, new Spot(0, false, 3, 3, 1, true), new Spot(2, true, 424, 237, 1, true), new Spot(0, true, 3, 237, 1, true))) {
            corner.clear();
            corner.progress("d", "raid", "Two guild raids", 1, 1, 2);
            corner.pop(null, Sign.GIFT, "A gift", "", 0);
            for (float now = 0; now < 1.4f; now += 1 / 60f) {
                corner.tick(now, true);
                corner.paint(under.clear(), over.clear(), letters, now, WIDE, TALL, spot, 0);
            }
            if (spot.across() == 0) assertEquals(3, under.left());
            else assertEquals(424, under.right());
            if (spot.up()) assertTrue(under.bottom() <= 238 && under.bottom() >= 236 && under.top() > 180, "" + under.bottom());
            else assertEquals(3, under.top());
            assertEquals("hit 50", heard.removeLast());
        }
    }

    @Test
    void aPaymentWithoutANameIsOnlyItsNumber() {
        corner.pop(null, Sign.SHARD, "", "", 20);
        play(0, .3f);
        assertEquals(List.of("+20"), texts.stream().filter(text -> !text.isEmpty()).toList());
    }

    @Test
    void theSentenceStaysWholeUntilTheEnd() {
        corner.progress("d", "raid", "Finish 4 guild raids", 1, 4, 4);
        corner.card("d", "Finish 4 guild raids", 10, true);
        boolean paid = false;
        frame(0);
        for (float now = .1f; now < 3; now += 1 / 60f) {
            frame(now);
            assertTrue(texts.contains("Finish 4 guild raids"), texts + " at " + now);
            assertFalse(texts.contains("+10") && texts.contains("4 / 4"), "the shards come with the tick, at " + now);
            paid |= texts.contains("+10");
        }
        assertTrue(paid);
    }

    @Test
    void theBoxKeepsItsWidthAtTheHit() {
        corner.progress("d", "raid", "Four guild raids", 1, 1, 4);
        play(0, .3f);
        int left = under.left();
        for (float now = .3f; now < 1.6f; now += 1 / 60f) {
            frame(now);
            assertEquals(left, under.left(), 1, "the box jumped at " + now);
        }
        assertTrue(texts.contains("+1"));
    }

    @Test
    void iconsJoinNeighbouringDots() {
        for (odyssey.ui.Thing thing : odyssey.ui.Thing.values()) {
            Sign.thing(under.clear(), thing, 100, 100, 2);
            int area = 0, dots = 0;
            for (int i = 0; i < under.count(); i++) {
                area += under.get(i, 2) * under.get(i, 3);
                if (i > 0 && under.get(i, 1) == under.get(i - 1, 1) && under.get(i, 0) == under.get(i - 1, 0) + under.get(i - 1, 2)) assertNotEquals(under.get(i - 1, 4), under.get(i, 4), thing + " splits a run");
            }
            for (int y = 0; y < thing.tall; y++) for (int x = 0; x < thing.wide; x++) if (thing.color(x, y) != 0) dots++;
            assertEquals(dots * 4, area, thing + " is drawn whole");
        }
        for (int i = 0; i < Corner.MOST; i++) corner.progress("e" + i, "war", "Finish 4 of these", 1, 3, 4);
        play(0, 1.3f);
        assertTrue(under.count() < 350, "three boxes take " + under.count());
    }

    @Test
    void hiddenRewardsMakeNoSoundAndLeaveNothingBehind() {
        corner.pop(null, Sign.SHARD, "Boat race", "", 40);
        corner.progress("d", "raid", "Two guild raids", 1, 1, 2);
        for (float now = 0; now < 2; now += 1 / 60f) corner.tick(now, true, false);
        assertTrue(heard.isEmpty() && corner.isEmpty(), heard.toString());
        corner.tick(2, true, true);
        assertTrue(heard.isEmpty() && !corner.showing(), "what came while it was hidden doesn't come back");
    }

    @Test
    void itStaysOnTheScreenAfterTheWindowShrinks() {
        for (int across = 0; across < 3; across++) for (boolean up : new boolean[] {false, true}) for (int dot = 1; dot < 4; dot++) for (int far : new int[] {-900, 0, 60, 900}) {
            Spot spot = Corner.place(List.of(), new Spot(across, up, far, far, dot, true), 480, 270, new Box(0, 0, 150, 60));
            int w = 150 * dot, h = 60 * dot, left = across == 0 ? spot.x() : across == 1 ? spot.x() - w / 2 : spot.x() - w, top = up ? spot.y() - h : spot.y();
            assertTrue(left >= 0 && left + w <= 480 && top >= 0 && top + h <= 270, spot + " from " + far);
            if (far == 60 && dot == 1 && across == 0 && !up) assertEquals(60, spot.x(), "a place that fits stays as it is");
        }
    }
}
