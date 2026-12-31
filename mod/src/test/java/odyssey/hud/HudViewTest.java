package odyssey.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import odyssey.Screen;
import odyssey.level.Show;
import odyssey.map.Pins;
import odyssey.preview.Preview.Stage;
import odyssey.preview.Yard;
import odyssey.settings.Settings;
import odyssey.ui.Key;
import odyssey.ui.Quads;
import odyssey.ui.Spans;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

final class HudViewTest {
    private final Yard yard = new Yard();

    private HudView view(Hud hud) { return new HudView(hud, yard); }

    @AfterEach
    void close() { OnDisk.close(); }

    private Stage stage() { return Screen.stage(2, true); }

    private static Hud crowded() {
        Hud hud = new Hud(null);
        Place corner = new Place(0, 0, 8, 8, 100, true);
        hud.set(hud.layout().with(1, corner.shown(false)).with(2, corner.shown(false)).with(3, corner).with(4, corner));
        hud.tick(new Around());
        return hud;
    }

    @Test
    void aResizeWhilePlayingMovesTheTakenPlacesToo() {
        Hud hud = crowded();
        HudView view = view(hud);
        Stage stage = stage();
        stage.ui.calm();
        stage.ui.open(view, 0);
        stage.ui.frame(0, 960, 540, 2, true, false);
        Box pushed = view.spots().getLast();
        assertTrue(yard.asked == 1 && pushed.y() > 16 && pushed.x() == 16, "the second one makes room downwards, at " + pushed);
        for (int i = 1; i < 50; i++) stage.ui.frame(i / 60f, 960, 540, 2, true, false);
        assertEquals(1, yard.asked);
        yard.taken = List.of(new Box(0, 130, 640, 400));
        stage.ui.frame(1, 1280, 720, 2, true, false);
        assertEquals(2, yard.asked);
        assertFalse(view.spots().getLast().hits(yard.taken), view.spots().getLast() + " is where the chat is now");
        yard.scale = 3;
        stage.ui.invalidate();
        stage.ui.frame(1.1f, 1280, 720, 2, true, false);
        assertEquals(3, yard.asked);
        assertFalse(hud.editing());
    }

    private record Open(Hud hud, HudView view, Stage stage) {
        Box spot(String name) {
            for (Element element : hud.elements) if (element.name.equals(name)) return view.spot(element);
            throw new AssertionError(name);
        }

        void take(String name) {
            Box box = spot(name);
            point(box.middle(true), box.middle(false));
            stage.ui.press();
        }

        void point(double x, double y) {
            stage.ui.point(x, y);
            stage.frame(stage.ui.now() + 1 / 60f);
        }
    }

    private Open editor() { return editor(new Hud(null)); }

    private Open editor(Hud hud) {
        hud.tick(new Around());
        HudView view = view(hud);
        Stage stage = Screen.stage(2, false);
        stage.ui.calm();
        stage.ui.open(view, 0);
        view.shown();
        stage.frame(0);
        stage.frame(1);
        return new Open(hud, view, stage);
    }

    @Test
    void whatIsDraggedStaysUnderThePointerAndNothingElseMoves() {
        Open open = editor();
        Box from = open.spot("Shopping list"), compass = open.spot("Compass");
        open.take("Shopping list");
        int free = 0;
        for (int step = 1; step < 300; step++) {
            double x = from.middle(true) + step * 2.7, y = from.middle(false) + 200 + 190 * Math.sin(step / 40.0);
            open.point(x, y);
            Box now = open.spot("Shopping list");
            double left = x - from.middle(true) + from.x(), top = y - from.middle(false) + from.y();
            boolean across = open.view.guides().stream().anyMatch(Magnets.Guide::upright), down = open.view.guides().stream().anyMatch(guide -> !guide.upright());
            assertEquals(Math.clamp(left, 0, 960 - from.w()), now.x(), across ? 9 : 1.5, "at step " + step);
            assertEquals(Math.clamp(top, 0, 540 - from.h()), now.y(), down ? 9 : 1.5, "at step " + step);
            if (!across && !down) free++;
            assertEquals(compass, open.spot("Compass"), "the others stay where they are");
            Quads q = open.stage.ui.quads;
            for (int i = 0; i < q.count(); i++) {
                assertEquals(0, q.data().getInt(i * Quads.BYTES + 24), "nothing trails behind, at step " + step);
                assertTrue(q.visible(i), "and no ghost is left, at step " + step);
            }
        }
        assertTrue(free > 100, "only " + free + " steps without a guide");
        assertTrue(open.view.guides().size() <= 2);
        open.stage.ui.release();
        open.stage.frame(9);
        assertFalse(open.spot("Shopping list").hits(open.spot("Compass")));
        assertTrue(open.view.guides().isEmpty(), "the line goes with the drag");
    }

    @Test
    void othersMakeRoomWhenItIsLetGo() {
        Open open = editor();
        Box compass = open.spot("Compass");
        open.take("Shopping list");
        open.point(compass.middle(true) + 14, compass.middle(false) + 14);
        open.point(compass.middle(true) + 15, compass.middle(false) + 15);
        assertEquals(compass, open.spot("Compass"));
        assertTrue(open.spot("Shopping list").hits(compass));
        open.stage.ui.release();
        open.stage.frame(9);
        assertFalse(open.spot("Shopping list").hits(open.spot("Compass")));
        assertFalse(compass.equals(open.spot("Compass")));
    }

    @Test
    void anotherModsElementIsNamedOnlyWhenSomethingIsDraggedOntoIt() {
        yard.others = List.of(new Other("Wynntils: Bombs", new Box(700, 300, 160, 80)));
        Open open = editor();
        open.point(500, 480);
        int before = open.stage.ui.quads.count();
        open.point(780, 340);
        assertEquals(before, open.stage.ui.quads.count(), "it is only there, and says nothing");
        open.take("Shopping list");
        open.point(500, 480);
        before = open.stage.ui.quads.count();
        open.point(770, 345);
        assertTrue(open.stage.ui.quads.count() > before + 10, "its outline and its name");
        open.stage.ui.release();
        open.stage.frame(9);
        assertTrue(open.spot("Shopping list").hits(yard.others.getFirst().box()), "where to put it stays your choice");
    }

    private static Goals.Goal goal(String name) { return new Goals.Goal(name, List.of(new Goals.Need("Amber Ingot", 7))); }

    private int listed(Goals.Goal... goals) {
        Goals.load(List.of(goals));
        try {
            return editor().spot("Shopping list").h();
        } finally {
            Goals.load(List.of());
        }
    }

    @Test
    void anItemWithoutARecipeTakesOneLineOnTheShoppingList() {
        Goals.Goal boots = goal("Boots 60-65"), lantern = new Goals.Goal("Lantern", List.of(new Goals.Need("Lantern", 1)));
        int two = listed(boots), four = listed(boots, goal("Ring 10-13"));
        assertEquals((two + four) / 2, listed(boots, lantern));
    }

    @Test
    void theShoppingListNeedsNoHud(@TempDir Path folder) {
        Path file = folder.resolve("hud.txt");
        Goals.load(List.of());
        Hud first = OnDisk.open(file);
        first.flush();
        Goals.toggle(goal("Boots 60-65"));
        first.flush();
        Goals.load(List.of());
        Hud second = OnDisk.open(file);
        second.flush();
        assertEquals(List.of(goal("Boots 60-65")), Goals.all());
        Goals.toggle(goal("Ring 10-13"));
        second.flush();
        Goals.load(List.of());
        OnDisk.open(file).flush();
        assertEquals(List.of(goal("Boots 60-65"), goal("Ring 10-13")), Goals.all());
        Goals.load(List.of());
    }

    @Test
    void whatWasAddedBeforeTheFileIsReadJoinsTheOldList(@TempDir Path folder) throws IOException {
        Path file = folder.resolve("hud.txt");
        Hud old = new Hud(null);
        Files.write(file, Keeper.lines(new History.State(0, List.of(old.layout(), old.layout(), old.layout())), List.of(goal("Boots 60-65"))));
        Goals.load(List.of());
        Hud hud = OnDisk.open(file);
        Goals.toggle(goal("Ring 10-13"));
        hud.flush();
        assertEquals(List.of(goal("Boots 60-65"), goal("Ring 10-13")), Goals.all());
        assertTrue(Files.readString(file).contains("Boots 60-65") && Files.readString(file).contains("Ring 10-13"));
        Goals.load(List.of());
    }

    @Test
    void aLayoutChosenBeforeTheFileIsReadStays(@TempDir Path folder) throws IOException {
        Path file = folder.resolve("hud.txt");
        Hud old = new Hud(null);
        Layout saved = old.layout().with(1, new Place(0, 0, 33, 44, 125, true)), edited = old.layout().with(1, new Place(2, 2, 5, 6, 100, true));
        Files.write(file, Keeper.lines(new History.State(2, List.of(saved, saved, saved)), List.of()));
        Hud hud = OnDisk.open(file);
        hud.set(edited);
        hud.slot(1);
        hud.flush();
        assertEquals(1, hud.slot());
        assertEquals(saved, hud.layout());
        hud.slot(0);
        assertEquals(edited, hud.layout());
        hud.flush();
        Hud again = OnDisk.open(file);
        again.flush();
        assertEquals(0, again.slot());
        assertEquals(edited, again.layout());
    }

    @Test
    void closingWhileDraggingLetsGo() {
        Open open = editor();
        open.take("Shopping list");
        open.point(300, 300);
        open.view.left();
        Layout dropped = open.hud.layout();
        open.view.shown();
        open.point(700, 400);
        open.stage.ui.release();
        open.stage.frame(3);
        assertEquals(dropped, open.hud.layout());
        assertTrue(open.view.guides().isEmpty());
    }

    @Test
    void whatLiesUnderAnOpenChatStepsAsideUntilItCloses() {
        Hud hud = crowded();
        hud.set(hud.layout().with(3, new Place(0, 0, 8, 8, 100, true)).with(4, new Place(2, 2, 8, 72, 100, true)));
        HudView view = view(hud);
        Stage stage = Screen.stage(2, false);
        stage.ui.calm();
        stage.ui.open(view, 0);
        stage.frame(0);
        stage.frame(1);
        int all = showing(stage);
        assertTrue(all > 4);
        Layout before = hud.layout();
        List<Box> places = view.spots();
        hud.cover(List.of(new Box(700, 0, 200, 100)));
        stage.frame(2);
        assertEquals(all, showing(stage), "a chat somewhere else changes nothing");
        hud.cover(List.of(new Box(0, 10, 640, 400), new Box(0, 484, 960, 56)));
        assertTrue(stage.ui.frame(3, 960, 540, 2, false, false));
        assertEquals(0, showing(stage));
        assertFalse(stage.ui.frame(4, 960, 540, 2, false, false), "and it is painted once, not again and again");
        hud.cover(List.of(new Box(0, 0, 960, 540)));
        for (int i = 0; i < 3; i++) {
            stage.ui.invalidate();
            stage.frame(4 + i * .2f);
            assertFalse(stage.ui.quads.crowded(), "nothing to draw is no reason for the simple look");
        }
        assertEquals(0, stage.ui.quads.count());
        assertEquals(0, stage.ui.quads.layers());
        assertEquals(before, hud.layout(), "the saved layout stays the same");
        hud.cover(List.of());
        stage.frame(5);
        assertEquals(all, showing(stage));
        assertEquals(places, view.spots(), "everything is back in its place");
        hud.cover(List.of(new Box(0, 10, 640, 400)));
        view.shown();
        stage.frame(6);
        assertTrue(showing(stage) > all, "the editor shows everything");
    }

    @Test
    void behindAnOpenScreenOnlyTheShoppingListHelps() {
        Stage stage = Screen.stage(2, false);
        Hud hud = stage.hud(false);
        HudView view = (HudView) stage.ui.view();
        stage.frame(1);
        int all = view.seen().size();
        assertTrue(all > 1);
        Box list = view.spot(hud.elements.get(1));
        hud.over(Hud.Over.CONTAINER);
        stage.frame(2);
        assertEquals(List.of(list), view.seen(), "beside a chest the list stays where it is");
        hud.over(Hud.Over.SCREEN);
        stage.frame(3);
        assertEquals(List.of(), view.seen());
        assertEquals(0, showing(stage), "and nothing fades out behind the inventory");
        hud.over(Hud.Over.WORLD);
        stage.frame(4);
        assertEquals(all, view.seen().size());
    }

    @ParameterizedTest
    @CsvSource({"427,240,2", "480,270,4", "860,360,4"})
    void nothingOfOursLiesOnTheWordsOfALevelUp(int wide, int high, int dot) {
        Pins.Pin pin = new Pins.Pin("Old Mill", 90, 60, 200, 0xFFFFFFFF);
        Pins.add(pin);
        try {
            itMakesRoom(wide, high, dot);
        } finally {
            Pins.remove(pin);
        }
    }

    private void itMakesRoom(int wide, int high, int dot) {
        yard.scale = dot;
        Hud hud = crowded();
        Show sized = Show.level(20, false);
        sized.size(wide * dot, high * dot);
        hud.set(hud.layout().with(1, new Place(1, 0, 0, (Math.round(sized.y()) + Show.WORDS * sized.dot()) / dot - 4, 100, true)).with(3, new Place(2, 2, 8, 8, 100, true)));
        hud.tick(new Around());
        HudView view = view(hud);
        for (boolean still : new boolean[] {false, true}) {
            hud.dark(List.of());
            Stage stage = Screen.stage(dot, still, wide, high);
            stage.ui.calm();
            stage.ui.open(view, 0);
            stage.frame(0);
            stage.frame(1);
            Show show = Show.level(20, still);
            show.size(wide * dot, high * dot);
            int left = show.left(44), size = show.dot() * 2;
            Box words = new Box(left, Math.round(show.y()) + Show.WORDS * show.dot(), 44 * size, 10 * size);
            List<Box> places = view.spots(), seen = List.copyOf(view.seen());
            int all = showing(stage), under = on(stage, words);
            assertTrue(under > 0, "without the night they would lie on each other");
            hud.dark(show.night(0));
            stage.frame(2);
            stage.frame(2.1f);
            assertEquals(!still, stage.ui.quads.count() > showing(stage), "it fades out softly, or is simply gone");
            stage.frame(2.5f);
            assertEquals(0, on(stage, words));
            assertTrue(showing(stage) > 0 && showing(stage) < all, "what lies outside stays");
            assertEquals(seen, view.seen(), "and pop-ups do not jump into the free place");
            hud.dark(show.night(show.length()));
            stage.frame(3);
            assertEquals(all, showing(stage));
            assertEquals(places, view.spots());
            assertEquals(!still, rising(stage, 3), "it comes back softly, or at once");
            hud.dark(List.of(new Box(0, 0, 1, 1)));
            stage.frame(3.1f);
            assertEquals(!still, rising(stage, 3.1f), "also when it is painted again on the way");
            hud.dark(List.of());
            stage.frame(4);
            assertFalse(rising(stage, 4));
        }
    }

    private static int on(Stage stage, Box words) {
        int out = 0;
        for (int i = 0; i < stage.ui.quads.count(); i++) {
            var quads = stage.ui.quads;
            if (quads.visible(i) && new Box(quads.left(i), quads.top(i), quads.width(i), quads.height(i)).hits(words)) out++;
        }
        return out;
    }

    private static boolean rising(Stage stage, float now) {
        for (int i = 0; i < stage.ui.quads.count(); i++) if (stage.ui.quads.rises(i, now)) return true;
        return false;
    }

    private static int showing(Stage stage) {
        int out = 0;
        for (int i = 0; i < stage.ui.quads.count(); i++) if (stage.ui.quads.visible(i)) out++;
        return out;
    }

    @Test
    void quittingWithTheEditorOpenKeepsTheLastChange(@TempDir Path folder) throws IOException {
        Path file = folder.resolve("hud.txt");
        Hud hud = OnDisk.open(file);
        hud.flush();
        Open open = editor(hud);
        open.take("Shopping list");
        open.point(300, 300);
        Layout before = hud.layout();
        open.view.stop();
        assertFalse(before.equals(hud.layout()), "what was in the hand is dropped where it is");
        assertTrue(Files.readString(file).contains(hud.layout().text()));
    }

    @Test
    void aHeldHandleKeepsTheElementAndTheLayout() {
        for (int before : new int[] {0, 6}) {
            Open open = editor();
            open.take("Shopping list");
            open.stage.ui.release();
            open.stage.frame(open.stage.ui.now() + 1);
            Box box = open.spot("Shopping list");
            open.point(box.right() + 4, box.bottom() + 4);
            open.stage.ui.press();
            for (int i = 1; i <= before; i++) open.point(box.right() + 4 + i * 6, box.bottom() + 4 + i * 6);
            Layout layout = open.hud.layout();
            for (Runnable press : List.<Runnable>of(() -> open.view.key(Key.DELETE), () -> open.view.takes("2"), () -> open.view.takes("+"), () -> open.view.key(Key.UNDO), () -> open.view.key(Key.RIGHT))) {
                press.run();
                open.stage.frame(open.stage.ui.now() + 1 / 60f);
                assertEquals(layout, open.hud.layout(), "nothing changes while the handle is held, after " + before + " steps");
            }
            for (int i = before; i <= 40; i++) open.point(box.right() + 4 + i * 6, box.bottom() + 4 + i * 6);
            open.stage.ui.release();
            open.stage.frame(open.stage.ui.now() + 1 / 60f);
            assertTrue(open.hud.layout().get(2).shown() && open.hud.layout().get(2).percent() > 100, "and letting go sets the size");
        }
    }

    @Test
    void theCornerBarKeepsOffOtherMods() {
        Open open = editor();
        Box home = open.view.tools().bar();
        yard.others = List.of(new Other("Another mod", new Box(home.x() - 20, home.y() - 10, 300, 200)));
        open.stage.frame(open.stage.ui.now() + 1);
        assertFalse(open.view.tools().bar().hits(yard.others.getFirst().box()), "it moves aside, now at " + open.view.tools().bar());
        yard.others = List.of(new Other("Another mod", new Box(0, 0, 960, 540)));
        open.stage.frame(open.stage.ui.now() + 1);
        assertFalse(open.view.tools().bar().hits(open.view.spots()), "with no room left, it still keeps off our own elements");
        yard.others = List.of();
        open.hud.set(open.hud.layout().with(2, new Place(2, 2, 8, 8, 100, true)));
        open.stage.ui.invalidate();
        open.stage.frame(open.stage.ui.now() + 1);
        assertFalse(open.view.tools().bar().hits(open.view.spots()), "nor does it cover an element in its corner");
    }

    @Test
    void theBarBesideAnElementNeverCoversAnother() {
        List<String> names = List.of("Shopping list", "Compass", "Notices");
        for (String name : names) {
            Open open = editor();
            open.hud.set(open.hud.layout().with(1, new Place(0, 0, 8, 50, 100, true)));
            open.stage.ui.invalidate();
            open.stage.frame(2);
            open.take(name);
            open.stage.ui.release();
            open.stage.frame(3);
            int[] at = Spans.of(open.stage.ui, "beside");
            Box bar = new Box(at[0] * 2, at[1] * 2, at[2] * 2, at[3] * 2);
            for (String other : names) assertFalse(bar.hits(open.spot(other)), name + "'s bar covers " + other + " at " + bar);
        }
    }

    @Test
    void theBackgroundChangesAtOnce() {
        Hud hud = crowded();
        HudView view = view(hud);
        Stage stage = stage();
        stage.ui.open(view, 0);
        stage.ui.frame(0, 960, 540, 2, true, false);
        String was = Settings.HUD_BACK.get();
        try {
            hud.tick(new Around());
            assertFalse(view.stale(), "nothing is new");
            Settings.HUD_BACK.set("Dark");
            hud.tick(new Around());
            assertTrue(view.stale(), "the HUD is drawn again");
        } finally {
            Settings.HUD_BACK.set(was);
        }
    }

    @Test
    void theSnapLineShowsOverAnything() {
        Open open = editor();
        Box from = open.spot("Shopping list");
        open.take("Shopping list");
        for (int step = 1; step < 300 && open.view.guides().isEmpty(); step++) open.point(from.middle(true) + step * 2.7, from.middle(false) + 200);
        Magnets.Guide guide = open.view.guides().getFirst();
        Quads q = open.stage.ui.quads;
        int white = 0, black = 0, dot = open.stage.ui.dot(), length = Math.min(guide.upright() ? 540 : 960, guide.to()) - Math.max(0, guide.from());
        for (int i = 0; i < q.count(); i++) {
            if (Math.min(q.width(i), q.height(i)) != dot || Math.abs(Math.max(q.width(i), q.height(i)) - length) > 1) continue;
            if (q.color(i, 0) == 0xFFFFFFFF) white++;
            if (q.color(i, 0) == open.stage.ui.theme().night) black++;
        }
        assertTrue(white > 0 && black > 0, "white for the dark, night blue for snow and sky, but found " + white + " and " + black + " for " + guide);
    }

    @Test
    void tabGoesPastTheHandleToTheToolsAndBack() {
        Open open = editor();
        List<String> way = new ArrayList<>();
        for (boolean shift : new boolean[] {false, true}) for (int i = 0; i < 16; i++) {
            open.stage.ui.shift(shift);
            open.stage.ui.key(Key.TAB, shift, false);
            open.stage.frame(open.stage.ui.now() + 1 / 60f);
            open.stage.frame(open.stage.ui.now() + 1 / 60f);
            way.add(open.stage.ui.focus());
        }
        assertFalse(way.contains("handle") || way.contains("game"), "it never rests where the keyboard can do nothing: " + way);
        assertTrue(way.contains("tool Smaller") && way.contains("tool Done"), "it reaches the tools: " + way);
        List<String> back = way.subList(16, 32);
        assertTrue(back.get(back.indexOf("tool Smaller") + 1).startsWith("element "), "and Shift goes back from them to the element: " + way);
    }

    @Test
    void theMenuKeyOpensWhatARightClickOpens() {
        Open open = editor();
        Consumer<Key> press = key -> {
            open.stage.ui.key(key, false, false);
            open.stage.frame(open.stage.ui.now() + 1 / 60f);
            open.stage.frame(open.stage.ui.now() + 1 / 60f);
        };
        press.accept(Key.MENU);
        assertEquals("row Layout 1", open.stage.ui.focus(), "nothing is chosen, so it's the menu of the whole HUD");
        press.accept(Key.MENU);
        assertFalse(open.view.tools().open(), "the same key closes it");
        while (!open.stage.ui.focus().equals("element 2")) press.accept(Key.TAB);
        press.accept(Key.MENU);
        assertEquals("row Hide", open.stage.ui.focus());
        press.accept(Key.ESCAPE);
        assertEquals("element 2", open.stage.ui.focus(), "Escape goes back to where you were");
        press.accept(Key.MENU);
        press.accept(Key.ENTER);
        assertFalse(open.hud.layout().get(2).shown(), "Enter hides it");
        while (!open.stage.ui.focus().equals("tool Done")) press.accept(Key.TAB);
        press.accept(Key.MENU);
        for (int i = 0; i < 5; i++) press.accept(Key.DOWN);
        assertEquals("row Start over", open.stage.ui.focus());
        press.accept(Key.ENTER);
        assertTrue(open.hud.layout().equals(open.hud.first()), "and everything is where it was at the start");
    }

    private static int white(Quads q, int wide, int tall) {
        int out = -1;
        for (int i = 0; i < q.count(); i++) if ((q.flags(i) & 7) == 0 && q.visible(i) && (q.color(i, 0) & 0xFFFFFF) == 0xFFFFFF && q.color(i, 0) >>> 24 > 200 && (wide == 0 || q.width(i) == wide) && (tall == 0 || q.height(i) == tall) && (wide + tall != 2 || q.width(i) + q.height(i) > 20)) out = i;
        assertTrue(out >= 0, "nothing white of " + wide + " by " + tall);
        return out;
    }

    private static void together(Open open, String what, boolean moves) {
        Quads q = open.stage.ui.quads;
        int square = white(q, 6, 6), side = white(q, 2, 0), below = white(q, 0, 2);
        float now = open.stage.ui.now(), far = 0;
        for (float t = 0; t < .4f; t += .004f) {
            far = Math.max(far, Math.abs(q.shift(square, now + t, false)) + Math.abs(q.shift(square, now + t, true)));
            assertEquals(q.left(side) + q.shift(side, now + t, false), q.left(square) + 2 + q.shift(square, now + t, false), .3, what + ": across, after " + t);
            assertEquals(q.top(below) + q.shift(below, now + t, true), q.top(square) + 2 + q.shift(square, now + t, true), .3, what + ": down, after " + t);
        }
        assertEquals(moves, far > 1, what + ": it moves");
    }

    @Test
    void theCornerSquareStaysOnTheOutlineInEveryFrame() {
        Open open = editor();
        open.take("Shopping list");
        for (int i = 1; i <= 30; i++) open.point(120 + i * 7, 40 + i * 9);
        open.stage.ui.release();
        open.stage.frame(open.stage.ui.now() + 1 / 60f);
        together(open, "let go", false);
        assertTrue(open.view.tools().waits(), "the bar comes when the element is there");
        open.stage.frame(open.stage.ui.now() + 1);
        assertFalse(open.view.tools().waits());
        for (int i = 0; i < 2; i++) {
            open.view.takes("+");
            open.stage.frame(open.stage.ui.now() + 1);
            together(open, "larger", false);
        }
        for (int i = 0; i < 3; i++) {
            int side = open.view.tools().side();
            open.view.key(Key.UNDO);
            open.stage.frame(open.stage.ui.now() + 1 / 60f);
            together(open, "undo " + i, true);
            assertEquals(side != open.view.tools().side(), open.view.tools().waits(), "the bar comes along on the same side, and otherwise waits");
            open.stage.frame(open.stage.ui.now() + 1);
        }
    }

    @Test
    void nothingPushesAnotherAsideAtFirst() throws IOException {
        Pins.Pin pin = new Pins.Pin("Old Mill", 90, 60, 200, 0xFFFFFFFF);
        Pins.add(pin);
        try {
            everythingStays();
        } finally {
            Pins.remove(pin);
        }
    }

    private void everythingStays() throws IOException {
        for (int[] window : new int[][] {{1920, 1080, 4}, {2560, 1440, 5}, {2560, 1440, 6}, {3840, 2160, 8}, {3440, 1440, 6}, {1280, 720, 3}}) for (int slot = 0; slot < Hud.SLOTS; slot++) {
            Hud hud = new Hud(null);
            hud.slot(slot);
            hud.set(hud.layout().with(Pinned.CODE, hud.layout().get(Pinned.CODE).shown(true)));
            hud.tick(new Around());
            HudView view = view(hud);
            Stage stage = stage();
            stage.ui.calm();
            stage.ui.open(view, 0);
            view.shown();
            stage.ui.frame(0, window[0], window[1], window[2], true, false);
            assertEquals(window[2], view.frame().dot());
            for (Element element : hud.elements) if (hud.layout().get(element.code).shown())
                assertEquals(view.place(element).box(view.frame(), element.wide, element.tall), view.spot(element), element.name + " in layout " + (slot + 1) + " at " + window[0] + "x" + window[1] + ", " + window[2] + " pixels per dot");
        }
    }
}
