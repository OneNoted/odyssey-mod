package odyssey.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
    void aBrokenLineChangesNothing() {
        Layout base = new Hud(null).layout();
        String text = base.text();
        for (String wrong : new String[] {"", "hello", "hud1:", "hud1:AAAA", text.substring(0, text.length() - 3), text.replace(text.charAt(9), text.charAt(9) == 'x' ? 'y' : 'x')}) assertNull(Layout.read(wrong, base), wrong);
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
