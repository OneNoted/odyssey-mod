package odyssey.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Random;
import odyssey.hud.Magnets.Pull;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

final class ArrangeTest {
    private static final Frame F = new Frame(1920, 1080, 4);
    private static final int M = Frame.MARGIN * 4, G = Frame.GAP * 4;

    private static Pull pull(Box raw, List<Box> others, List<Box> taken) { return new Magnets(F, others, taken, 7).pull(raw); }

    @AfterEach
    void close() { OnDisk.close(); }

    @Test
    void everyEdgePullsToTheSameMargin() {
        assertEquals(new Box(M, M, 200, 80), pull(new Box(40, 25, 200, 80), List.of(), List.of()).landing());
        assertEquals(new Box(1920 - M - 200, 1080 - M - 80, 200, 80), pull(new Box(1700, 975, 200, 80), List.of(), List.of()).landing());
    }

    @Test
    void theMiddleOfTheScreenPulls() {
        Pull pull = pull(new Box(870, 510, 200, 80), List.of(), List.of());
        assertEquals(new Box(860, 500, 200, 80), pull.landing());
        assertEquals(List.of(960, 540), pull.guides().stream().map(Magnets.Guide::at).toList());
    }

    @Test
    void edgesMiddlesAndGapsOfOthersPull() {
        Box other = new Box(400, 400, 300, 100);
        assertEquals(700 + G, pull(new Box(728, 420, 200, 60), List.of(other), List.of()).landing().x());
        assertEquals(400, pull(new Box(410, 700, 200, 60), List.of(other), List.of()).landing().x());
        assertEquals(500, pull(new Box(495, 700, 200, 60), List.of(other), List.of()).landing().x());
        assertEquals(452, pull(new Box(457, 700, 200, 60), List.of(other), List.of()).landing().x());
    }

    @Test
    void equalGapsPull() {
        Box a = new Box(100, 200, 100, 80), b = new Box(272, 200, 100, 80);
        Pull pull = pull(new Box(450, 210, 100, 60), List.of(a, b), List.of());
        assertEquals(444, pull.landing().x());
        assertEquals(500, pull(new Box(490, 210, 100, 60), List.of(new Box(200, 200, 100, 80), new Box(800, 200, 100, 80)), List.of()).landing().x());
    }

    @Test
    void shiftTurnsMagnetsOffAndKeepsWholeDots() {
        Box raw = new Box(41, 26, 200, 80);
        Pull pull = new Magnets(F, List.of(), List.of(), 0).pull(raw);
        assertEquals(new Box(40, 28, 200, 80), pull.landing());
        assertTrue(pull.guides().isEmpty());
    }

    @Test
    void aMagnetNeverLeadsIntoATakenPlace() {
        Box taken = new Box(0, 0, 300, 60);
        Box landing = pull(new Box(40, 66, 200, 80), List.of(), List.of(taken)).landing();
        assertFalse(landing.hits(taken));
        assertEquals(60 + G, landing.y());
    }

    @Test
    void magnetsStillWorkInsideATakenPlace() {
        assertEquals(860, pull(new Box(866, 820, 200, 80), List.of(), List.of(new Box(596, 790, 728, 290))).landing().x());
        assertEquals(List.of(new Box(0, 0, 50, 50)), Box.outer(List.of(new Box(0, 0, 50, 50), new Box(5, 5, 10, 10), new Box(0, 0, 50, 50))));
    }

    @Test
    void theElementIsUnderThePointerToHalfADotOrInItsPlace() {
        for (int x = 0; x < 200; x++) {
            Pull pull = pull(new Box(x, 300, 200, 80), List.of(), List.of());
            assertTrue(Math.abs(pull.landing().x() - x) <= F.dot() / 2 || !pull.guides().isEmpty(), x + " is shown at " + pull.landing());
        }
    }

    @Test
    void everythingSitsOnWholeDotsInEveryWindow() {
        for (int dot = 1; dot <= 6; dot++) for (int wide = 639; wide < 660; wide++) {
            Frame f = new Frame(wide, wide * 3 / 4, dot);
            for (int across = 0; across < 3; across++) for (int down = 0; down < 3; down++) {
                Place place = new Place(across, down, 3, 5, 100, true);
                Box box = place.box(f, 61, 17);
                assertTrue(box.x() % dot == 0 && box.y() % dot == 0, box + " in " + f);
                assertEquals(box, Place.of(box, f, 100).box(f, 61, 17), "it comes back to the same place in " + f);
            }
            for (int x = 0; x < wide; x += 7) {
                Box landing = new Magnets(f, List.of(new Box(100 / dot * dot, 40 / dot * dot, 33 * dot, 9 * dot)), List.of(new Box(301, 201, 77, 33)), 4).pull(new Box(x, x / 2, 20 * dot, 10 * dot)).landing();
                assertTrue(landing.x() % dot == 0 && landing.y() % dot == 0, landing + " in " + f);
                Box free = Room.free(landing, List.of(new Box(x - 5, x / 2 - 3, 41, 29)), f);
                assertTrue(free.x() % dot == 0 && free.y() % dot == 0, free + " in " + f);
            }
        }
    }

    @Test
    void anElementKeepsItsCornerInEveryWindowAndScale() {
        Box low = new Box(1920 - M - 200, 1080 - M - 80, 200, 80);
        Place place = Place.of(low, F, 100);
        assertEquals(new Place(2, 2, 8, 8, 100, true), place);
        for (Frame f : List.of(new Frame(1280, 720, 2), new Frame(2560, 1440, 5), new Frame(3840, 2160, 8), new Frame(480, 270, 1), new Frame(2560, 1080, 4))) {
            Box box = place.box(f, 50, 20);
            assertEquals(f.w() - 8 * f.dot(), box.right());
            assertEquals(f.h() - 8 * f.dot(), box.bottom());
        }
    }

    @Test
    void theAnchorIsTheNearestOne() {
        assertEquals(new Place(1, 0, 0, 8, 100, true), Place.of(new Box(860, 32, 200, 80), F, 100));
        assertEquals(new Place(0, 1, 8, -3, 100, true), Place.of(new Box(32, 488, 200, 80), F, 100));
        assertEquals(new Place(1, 1, 10, 0, 100, true), Place.of(new Box(900, 500, 200, 80), F, 100));
    }

    @Test
    void aPlaceComesBackToTheSameDotAndStaysOnTheScreen() {
        Random dice = new Random(5);
        for (int i = 0; i < 5000; i++) {
            Frame f = new Frame(480 + dice.nextInt(3400), 270 + dice.nextInt(1900), 1 + dice.nextInt(8));
            int wide = 20 + dice.nextInt(30), tall = 10 + dice.nextInt(20), w = wide * f.dot(), h = tall * f.dot();
            if (w > f.w() || h > f.h()) continue;
            Box box = new Box(dice.nextInt(f.w() - w + 1), dice.nextInt(f.h() - h + 1), w, h).within(f);
            Box back = Place.of(box, f, 100).box(f, wide, tall);
            assertTrue(Math.abs(back.x() - box.x()) <= f.dot() / 2 && Math.abs(back.y() - box.y()) <= f.dot() / 2, box + " became " + back);
            Box other = Place.of(box, f, 100).box(new Frame(640, 360, 1), wide, tall);
            assertTrue(other.x() >= 0 && other.y() >= 0 && other.right() <= 640 && other.bottom() <= 360);
        }
    }

    @Test
    void othersMakeRoomAndOnlyAsFarAsNeeded() {
        Box held = new Box(400, 400, 200, 80), near = new Box(550, 410, 200, 80), far = new Box(1200, 410, 200, 80);
        Box[] out = Room.settle(new Box[] {near, held, far}, 1, List.of(), F);
        assertEquals(new Box(600 + G, 410, 200, 80), out[0]);
        assertEquals(held, out[1]);
        assertEquals(far, out[2]);
    }

    @Test
    void nothingEverOverlaps() {
        Random dice = new Random(9);
        List<Box> taken = List.of(new Box(596, 808, 728, 272), new Box(0, 600, 640, 320));
        for (int round = 0; round < 2000; round++) {
            Box[] all = new Box[6];
            for (int i = 0; i < all.length; i++) {
                int w = 100 + dice.nextInt(125) * 4, h = 60 + dice.nextInt(40) * 4;
                all[i] = new Box(dice.nextInt((1920 - w) / 4) * 4, dice.nextInt((1080 - h) / 4) * 4, w, h);
            }
            Box[] out = Room.settle(all, round % 6, taken, F);
            assertEquals(all[round % 6], out[round % 6]);
            for (int i = 0; i < 6; i++) {
                assertEquals(out[i], out[i].within(F));
                for (int j = 0; j < i; j++) assertFalse(out[i].hits(out[j]), round + ": " + out[i] + " covers " + out[j]);
                for (Box one : taken) assertTrue(!out[i].hits(one) || all[i].hits(one), round + ": pushed into a taken place");
            }
        }
    }

    @Test
    void aSmallScreenPutsACardOverTheChatRatherThanOverAnotherCard() {
        Frame small = new Frame(320, 240, 1);
        List<Box> taken = List.of(new Box(149, 2, 182, 46), new Box(0, 150, 160, 80));
        Box[] out = Room.settle(new Box[] {new Box(69, 52, 181, 39), new Box(8, 8, 156, 45), new Box(150, 8, 162, 34), new Box(69, 133, 243, 35)}, -1, taken, small);
        for (int i = 0; i < 4; i++) for (int j = 0; j < i; j++) assertFalse(out[i].hits(out[j]), out[i] + " covers " + out[j]);
    }

    @Test
    void aLayoutSurvivesAsOneShortLine() {
        Random dice = new Random(3);
        Layout base = new Hud(null).layout();
        for (int round = 0; round < 500; round++) {
            Layout layout = base;
            for (int code = 1; code <= 6; code++) layout = layout.with(code, new Place(dice.nextInt(3), dice.nextInt(3), dice.nextInt(2000) - 1000, dice.nextInt(1000) - 500, 50 + dice.nextInt(150), dice.nextBoolean()));
            assertTrue(layout.text().length() <= 64, layout.text());
            assertEquals(layout, Layout.read("[12:00] Someone: try " + layout.text() + " it's good", base));
        }
    }

    @Test
    void aLineFromBeforeTheQuestStillFits() {
        Layout base = new Hud(null).layout(), read = Layout.read("hud1:ARMAaGQCEBAQZAMGEGBkBBYQOGQFARAAZAw", base);
        assertEquals(new Place(1, 0, 0, 52, 100, true), read.get(1));
        assertEquals(base.get(Pinned.CODE), read.get(Pinned.CODE));
    }

    @Test
    void aBrokenLineChangesNothing() {
        Layout base = new Hud(null).layout();
        String text = base.text();
        for (String wrong : new String[] {"", "hello", "hud1:", "hud1:AAAA", text.substring(0, text.length() - 3), text.replace(text.charAt(9), text.charAt(9) == 'x' ? 'y' : 'x')}) assertNull(Layout.read(wrong, base), wrong);
    }

    @Test
    void undoGoesBackFarAndANewChangeEndsRedo() {
        Hud hud = new Hud(null);
        Layout start = hud.layout();
        for (int i = 1; i <= 400; i++) hud.set(hud.layout().with(1, new Place(0, 0, i, 0, 100, true)));
        for (int i = 0; i < 400; i++) hud.step(-1);
        assertEquals(start, hud.layout());
        assertFalse(hud.can(-1));
        for (int i = 0; i < 400; i++) hud.step(1);
        assertEquals(400, hud.layout().get(1).x());
        hud.step(-1);
        hud.set(hud.layout().with(1, new Place(0, 0, 7, 0, 100, true)));
        assertFalse(hud.can(1));
    }

    @Test
    void undoReturnsToTheLayoutItChanged() {
        Hud hud = new Hud(null);
        Layout before = hud.layout();
        hud.set(before.with(1, new Place(0, 0, 70, 0, 100, true)));
        hud.slot(2);
        assertNotEquals(before, hud.layout());
        hud.step(-1);
        assertEquals(0, hud.slot());
        assertEquals(before, hud.layout());
    }

    @Test
    void theFileKeepsLayoutsAndTheShoppingList() {
        Hud hud = new Hud(null);
        History.State state = new History.State(2, List.of(hud.layout(), hud.layout(), hud.layout()));
        List<Goals.Goal> goals = List.of(new Goals.Goal("Boots 60-65", List.of(new Goals.Need("Amber Ingot", 7), new Goals.Need("Kelp String", 14))));
        Keeper.Saved back = Keeper.parse(Keeper.lines(state, goals));
        assertEquals(2, back.slot());
        assertEquals(goals, back.goals());
        assertEquals(hud.layout(), Layout.read(back.layouts().get(1), hud.layout()));
    }

    @Test
    void savingBeforeTheFileIsReadLosesNothing(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) throws java.io.IOException {
        java.nio.file.Path file = folder.resolve("hud.txt");
        Hud first = new Hud(null);
        Layout mine = first.layout().with(1, new Place(0, 0, 33, 44, 125, true));
        java.nio.file.Files.write(file, Keeper.lines(new History.State(1, List.of(first.layout(), mine, first.layout())), List.of()));
        Hud hud = OnDisk.open(file);
        hud.save();
        hud.flush();
        hud.tick(new Around());
        hud.flush();
        assertEquals(mine, hud.layout());
        assertTrue(java.nio.file.Files.readString(file).contains(mine.text()));
    }

    @Test
    void materialsAreFoundUnderEveryNameTheGameGivesThem() {
        for (String shown : new String[] {"Amber Ingot", "§fAmber Ingot §6[§e✫§8✫✫§6]", "Refined Amber Ingot", "\uE001Amber Ingot"}) assertEquals("amber ingot", Goals.plain(shown));
    }

    @Test
    void anotherModsElementCountsOnlyWhereItReallyDraws() {
        List<Other> all = List.of(new Other("Sun", new Box(800, 400, 900, 180)), new Other("Coordinates", new Box(300, 20, 300, 60)));
        List<int[]> seen = List.of(new int[] {0, 0, 480, 270}, new int[] {110, 8, 150, 15}, new int[] {110, 17, 180, 24});
        assertEquals(List.of(new Other("Coordinates", new Box(440, 32, 280, 64))), Other.drawn(List.of(all.get(0), new Other("Coordinates", new Box(420, 20, 340, 80))), seen, 4));
        assertEquals(List.of(), Other.drawn(all, List.of(), 4));
    }

    @Test
    void theFirstLayoutShowsNothingThatIsAlwaysThere() {
        assertFalse(new Hud(null).layout().get(3).shown() || new Hud(null).layout().get(5).shown());
        assertEquals(Map.of(), new Around().carried);
    }

    @Test
    void aBorderBelongsToOneTerritoryAndTheSmallestWins() {
        String json = "{\"West\":{\"location\":{\"start\":[0,0],\"end\":[100,100]}},\"East\":{\"location\":{\"start\":[100,0],\"end\":[250,100]}},\"Well\":{\"location\":{\"start\":[90,40],\"end\":[95,45]}}}";
        Lands lands = new Lands(odyssey.lookup.Catalogue.parse(Map.of("territories", json.getBytes(java.nio.charset.StandardCharsets.UTF_8))), 1);
        assertEquals("West", lands.at(99.9, 50).name());
        assertEquals("East", lands.at(100, 50).name());
        assertEquals("Well", lands.at(92, 42).name());
        assertEquals("West", lands.at(95, 42).name());
        assertEquals(null, lands.at(250, 50));
    }

    @Test
    void theCompassPointsTheRightWay() {
        Around around = new Around();
        around.yaw = 180;
        assertEquals(0, around.turn(0, -100), .01f);
        assertEquals(90, around.turn(100, 0), .01f);
        assertEquals(-90, around.turn(-100, 0), .01f);
        around.yaw = -90;
        assertEquals(0, around.turn(100, 0), .01f);
    }
}
