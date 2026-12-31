package odyssey.level;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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

    @Test
    void theCometEndsWhereTheBarEnds() {
        for (Spot spot : List.of(HOME, new Spot(0, false, 3, 3, 1, true), new Spot(1, false, 240, 3, 1, true), new Spot(2, true, 477, 267, 1, true))) for (int done : new int[] {1, 13, 50, 99, 100}) {
            corner.clear();
            heard.clear();
            corner.progress("e", "raid", "A hundred boat races", 1, done, 100);
            boolean flew = false;
            for (float now = 0; now < 1.6f; now += 1 / 60f) {
                frame(now, spot, true);
                if (corner.fall().flying() == 0) continue;
                float[] comet = corner.fall().comet(0), bar = corner.fall().bar(0);
                float born = comet[6], end = comet[4], at = heard.isEmpty() ? bar[0] + (bar[2] - bar[0]) * done / 100f : bar[0] + (bar[2] - bar[0]) * bar[5];
                assertEquals(at, end, 4, "at " + now + ", " + done);
                if (heard.isEmpty() || born > .5f) assertEquals(at, end, .51f, "at " + now + ", " + done);
                assertEquals(heard.isEmpty(), born < 0, "the sound comes with the hit");
                flew |= born < 0;
            }
            assertTrue(flew);
        }
    }

    @Test
    void nothingChangesBeforeTheHit() {
        corner.progress("d", "raid", "Four guild raids", 1, 1, 4);
        play(0, 1.7f);
        assertTrue(texts.contains("1 / 4"), texts.toString());
        corner.progress("d", "raid", "Four guild raids", 1, 2, 4);
        for (float now = 1.7f; heard.size() < 2; now += 1 / 60f) {
            frame(now);
            assertTrue(now < 1.7f + Corner.GATHER + Corner.FLIGHT + .05f);
            assertEquals(heard.size() < 2 ? .25f : .5f, corner.fall().bar(0)[5]);
            assertTrue(texts.contains(heard.size() < 2 ? "1 / 4" : "2 / 4"), texts + " at " + now);
        }
        assertEquals(List.of("HIT 25", "HIT 50"), heard);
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
    void atMostThreeAreThereAndTheRestWaits() {
        for (int i = 0; i < 30; i++) corner.pop(null, Sign.GIFT, "A gift from G" + i, "", 0);
        frame(0);
        assertEquals(Corner.MOST, corner.rows().size());
        assertTrue(corner.waiting() <= 12);
        corner.progress("d", "raid", "Two guild raids", 1, 1, 2);
        play(0, 6);
        assertTrue(corner.rows().getFirst().bar);
        play(6, 60);
        assertTrue(corner.isEmpty());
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

    @Test
    void neverMoreCometsThanTheShaderHolds() {
        for (int i = 0; i < 3; i++) corner.pop(null, Sign.SHARD, "Boat race " + i, "", 4_000);
        play(0, 3);
        assertTrue(corner.fall().flying() <= Fall.COMETS);
        assertEquals(3, heard.stream().filter("LAST 100"::equals).count());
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

    @Test
    void theNextOneWaitsUntilTheLeavingOneIsGone() {
        corner.progress("d", "raid", "Two guild raids", 1, 1, 2);
        play(0, 1);
        corner.pop(null, Sign.EVENT, "Boat race", "21:00", 0);
        boolean left = false;
        for (float now = 1; now < 8; now += 1 / 60f) {
            frame(now);
            int[] name = null, race = null;
            for (int i = 0; i < texts.size(); i++) {
                if (texts.get(i).equals("Two guild raids")) name = words.get(i);
                if (texts.get(i).equals("Boat race")) race = words.get(i);
            }
            if (race != null && name != null) assertTrue(race[2] >= name[2] + 18, "they would lie on each other at " + now);
            left |= race != null && name == null && race[2] < 18;
        }
        assertTrue(left, "and then it takes the free place");
    }

    @Test
    void withoutCometsItIsAQuietNotice() {
        corner.ways(false, true, false, 5);
        corner.progress("d", "raid", "Two guild raids", 1, 1, 2);
        corner.pop(null, Sign.SHARD, "Boat race", "", 40);
        frame(.01f);
        assertTrue(corner.fall().seen() < .5f, "the night still fades in");
        nothingFlies(.01f, 1);
        assertTrue(texts.containsAll(List.of("+40", "1 / 2")), texts.toString());
        assertEquals(2, heard.size(), heard.toString());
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
    void aVisibleBarHoldsItsStepWhileAMenuIsOpen() {
        corner.progress("d", "raid", "Four guild raids", 1, 1, 4);
        play(0, 2.4f);
        corner.progress("d", "raid", "Four guild raids", 1, 2, 4);
        for (float now = 2.4f; now < 9; now += 1 / 60f) {
            frame(now, HOME, false);
            assertEquals(0, corner.fall().flying(), "something flew at " + now);
        }
        assertEquals(List.of("HIT 25"), heard);
        play(9, 10);
        assertEquals(List.of("HIT 25", "HIT 50"), heard);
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
    void aLongNameIsCutTheNumbersNeverAreAndNothingTouches() {
        String name = "The very long evening on which everybody races boats around the whole island!!!!";
        corner.progress("e", "guild", name, 61_000_000, 310_000_000L, 950_000_000L);
        corner.pop(null, Sign.EVENT, name, "Tue 20:00", 0);
        corner.pop(null, Sign.SHARD, name, "", 1_234);
        for (float now = 0; now < 3; now += 1 / 60f) {
            frame(now);
            Box room = corner.room(letters);
            for (int[] word : words) assertTrue(word[0] >= WIDE - 3 - room.w() && word[0] + word[1] <= WIDE - 3 + 3 && word[2] >= 0 && word[2] + word[3] <= 3 + room.h() + 4, String.join(",", texts) + " at " + now);
            for (int[] one : words) for (int[] two : words) if (one != two && one[2] == two[2]) assertTrue(one[0] + one[1] <= two[0] || two[0] + two[1] <= one[0], "two words touch at " + now + ": " + texts);
        }
        assertTrue(corner.room(letters).w() <= Corner.WIDEST);
        assertTrue(texts.containsAll(List.of("310M / 950M", "Tue 20:00", "+1,234")), texts.toString());
        assertEquals(3, texts.stream().filter(text -> text.endsWith("…") && text.length() > 8).count(), texts.toString());
    }

    private static Spot free(Spot from, int wide, int tall, Box... taken) { return Corner.place(List.of(taken), from, 427, 240, new Box(0, 0, wide, tall)); }

    @Test
    void itLiesOnAnotherOnlyWhereItCannotStepAside() {
        Box room = new Box(0, 0, 157, 93), wall = new Box(0, 0, 427, 240), bosses = new Box(122, 2, 182, 46);
        for (int across = 0; across < 3; across++) for (boolean up : new boolean[] {false, true}) {
            Spot from = new Spot(across, up, across == 0 ? 3 : across == 1 ? 213 : 424, up ? 237 : 3, 1, true);
            Box at = from.holds(room);
            assertTrue(at.x() >= 0 && at.right() <= 427 && at.y() >= 0 && at.bottom() <= 240, at.toString());
            assertEquals(from, Corner.place(List.of(wall), from, 427, 240, room));
        }
        Box beside = free(OLD, 157, 93, bosses).holds(room);
        assertTrue(beside.y() >= bosses.bottom() || beside.x() >= bosses.right(), beside.toString());
        assertEquals(new Box(1284, 12, 628, 372), new Spot(2, false, 1912, 12, 4, true).holds(room));
    }

    @Test
    void itGoesBesideWhatIsTooTallToStepBelow() {
        Box board = new Box(367, 20, 60, 145), bosses = new Box(122, 2, 182, 46);
        assertEquals(new Spot(2, false, 424, 51, 1, true), free(OLD, 157, 93, bosses));
        assertEquals(new Spot(2, false, 364, 51, 1, true), free(OLD, 157, 31, board, bosses));
        assertEquals(OLD, free(OLD, 157, 93, new Box(0, 0, 427, 240)));
        assertEquals(OLD, free(OLD, 157, 93, board, bosses), "three bars there would lie on the crosshair");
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
        for (Spot spot : List.of(HOME, new Spot(0, false, 3, 3, 1, true), new Spot(2, true, 477, 267, 1, true), new Spot(0, true, 3, 267, 1, true), new Spot(1, true, 240, 267, 1, true))) {
            corner.clear();
            corner.progress("d", "raid", "Two guild raids", 1, 1, 2);
            corner.pop(null, Sign.GIFT, "A gift", "", 0);
            for (float now = 0; now < 2.6f; now += 1 / 60f) frame(now, spot, true);
            Box room = corner.room(letters);
            int left = spot.across() == 0 ? 3 : spot.across() == 1 ? 240 - room.w() / 2 : 477 - room.w(), top = spot.up() ? 267 - room.h() : 3;
            assertTrue(dots.left() >= left && dots.right() <= left + room.w() + 1 && dots.top() >= top && dots.bottom() <= top + room.h(), spot + " " + room + " " + dots.left() + "-" + dots.right() + ", " + dots.top() + "-" + dots.bottom());
        }
    }

    @Test
    void aPaymentWithoutANameIsOnlyItsNumber() {
        corner.pop(null, Sign.SHARD, "", "", 20);
        play(0, 2);
        assertEquals(List.of("+20"), texts);
    }

    @Test
    void iconsAreDrawnWhole() {
        for (odyssey.ui.Thing thing : odyssey.ui.Thing.values()) {
            Sign.thing(dots.clear(), thing, 100, 100, 2);
            int area = 0, seen = 0;
            for (int i = 0; i < dots.count(); i++) area += dots.get(i, 2) * dots.get(i, 3);
            for (int y = 0; y < thing.tall; y++) for (int x = 0; x < thing.wide; x++) if (thing.color(x, y) != 0) seen++;
            assertEquals(seen * 4, area, thing + " is drawn whole");
        }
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
