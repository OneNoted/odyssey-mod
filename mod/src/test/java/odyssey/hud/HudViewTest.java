package odyssey.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import odyssey.map.Pins;
import odyssey.preview.Letters;
import odyssey.preview.Preview.Stage;
import odyssey.settings.Settings;
import odyssey.ui.Key;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class HudViewTest {
    private final Letters letters = Letters.own();
    private List<Box> taken = List.of();
    private List<Other> others = List.of();
    private int scale = 2, asked, done;

    HudViewTest() throws IOException {}

    private HudView view(Hud hud) {
        return new HudView(hud, new HudView.Outside() {
            @Override
            public List<Box> taken() {
                asked++;
                return taken;
            }

            @Override
            public int scale() { return scale; }

            @Override
            public List<Other> others() { return others; }

            @Override
            public void done() { done++; }

            @Override
            public void settings(String about) {}
        });
    }

    @AfterEach
    void close() { OnDisk.close(); }

    private Stage stage() { return new Stage(letters, 2, 0xFF4F7DF3, 0xFFC4D7FF, true); }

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
        assertTrue(asked == 1 && pushed.y() > 16 && pushed.x() == 16, "the second one makes room downwards, at " + pushed);
        for (int i = 1; i < 50; i++) stage.ui.frame(i / 60f, 960, 540, 2, true, false);
        assertEquals(1, asked);
        taken = List.of(new Box(0, 130, 640, 400));
        stage.ui.frame(1, 1280, 720, 2, true, false);
        assertEquals(2, asked);
        assertFalse(view.spots().getLast().hits(taken), view.spots().getLast() + " is where the chat is now");
        scale = 3;
        stage.ui.invalidate();
        stage.ui.frame(1.1f, 1280, 720, 2, true, false);
        assertEquals(3, asked);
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

    private Open editor() {
        Hud hud = new Hud(null);
        hud.tick(new Around());
        HudView view = view(hud);
        Stage stage = new Stage(letters, 2, 0xFF4F7DF3, 0xFFC4D7FF, false);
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
            odyssey.ui.Quads q = open.stage.ui.quads;
            for (int i = 0; i < q.count(); i++) {
                assertEquals(0, q.data().getInt(i * odyssey.ui.Quads.BYTES + 24), "nothing trails behind, at step " + step);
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
    void theKeyboardMovesByOneAndByTenAndEscapeOnlyClosesAMenu() {
        Open open = editor();
        open.take("Shopping list");
        open.stage.ui.release();
        Box box = open.spot("Shopping list");
        open.stage.keys(odyssey.ui.Key.RIGHT);
        open.stage.frame(2);
        assertEquals(box.x() + 2, open.spot("Shopping list").x());
        open.stage.ui.key(odyssey.ui.Key.UNDO, false, false);
        open.stage.frame(3);
        assertEquals(box, open.spot("Shopping list"));
        open.stage.ui.shift(true);
        open.stage.keys(odyssey.ui.Key.DOWN);
        open.stage.ui.shift(false);
        open.stage.frame(4);
        assertEquals(box.y() + 20, open.spot("Shopping list").y());
        open.view.tools().menu(null);
        open.stage.ui.invalidate();
        open.stage.frame(5);
        open.stage.keys(odyssey.ui.Key.ESCAPE);
        assertFalse(open.view.tools().open() || open.stage.closed);
        open.stage.keys(odyssey.ui.Key.ESCAPE);
        assertTrue(open.stage.closed);
    }

    @Test
    void aNewPlayerSeesAnEmptyScreen() {
        Hud hud = new Hud(null);
        hud.tick(new Around());
        HudView view = view(hud);
        Stage stage = stage();
        stage.ui.calm();
        stage.ui.open(view, 0);
        stage.frame(0);
        assertEquals(0, showing(stage));
    }

    @Test
    void anotherModsElementIsNamedOnlyWhenSomethingIsDraggedOntoIt() {
        others = List.of(new Other("Wynntils: Bombs", new Box(700, 300, 160, 80)));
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
        assertTrue(open.spot("Shopping list").hits(others.getFirst().box()), "where to put it stays your choice");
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
        Hud hud = new Hud(null);
        hud.tick(new Around());
        HudView view = view(hud);
        Stage stage = stage();
        stage.ui.calm();
        stage.ui.open(view, 0);
        view.shown();
        stage.frame(0);
        Box held = view.spots().getFirst();
        stage.ui.point(held.x() + 20, held.y() + 20);
        stage.ui.press();
        stage.ui.point(held.x() + 120, held.y() + 140);
        stage.frame(.1f);
        view.left();
        Layout dropped = hud.layout();
        view.shown();
        stage.frame(.2f);
        stage.ui.point(700, 400);
        stage.frame(.3f);
        stage.ui.release();
        stage.frame(.4f);
        assertEquals(dropped, hud.layout());
        assertTrue(view.guides().isEmpty());
    }

    @Test
    void whatLiesUnderAnOpenChatStepsAsideUntilItCloses() {
        Hud hud = crowded();
        hud.set(hud.layout().with(3, new Place(0, 0, 8, 8, 100, true)).with(4, new Place(2, 2, 8, 72, 100, true)));
        HudView view = view(hud);
        Stage stage = new Stage(letters, 2, 0xFF4F7DF3, 0xFFC4D7FF, false);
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
        hud.tick(new Around());
        HudView view = view(hud);
        Stage stage = stage();
        stage.ui.calm();
        stage.ui.open(view, 0);
        view.shown();
        stage.frame(0);
        Box held = view.spots().getFirst();
        stage.ui.point(held.x() + 20, held.y() + 20);
        stage.ui.press();
        stage.ui.point(held.x() + 120, held.y() + 140);
        stage.frame(.1f);
        Layout before = hud.layout();
        view.stop();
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
        others = List.of(new Other("Another mod", new Box(home.x() - 20, home.y() - 10, 300, 200)));
        open.stage.frame(open.stage.ui.now() + 1);
        assertFalse(open.view.tools().bar().hits(others.getFirst().box()), "it moves aside, now at " + open.view.tools().bar());
        others = List.of(new Other("Another mod", new Box(0, 0, 960, 540)));
        open.stage.frame(open.stage.ui.now() + 1);
        assertFalse(open.view.tools().bar().hits(open.view.spots()), "with no room left, it still keeps off our own elements");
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
        odyssey.ui.Quads q = open.stage.ui.quads;
        int white = 0, black = 0, dot = open.stage.ui.dot(), length = Math.min(guide.upright() ? 540 : 960, guide.to()) - Math.max(0, guide.from());
        for (int i = 0; i < q.count(); i++) {
            if (Math.min(q.width(i), q.height(i)) != dot || Math.abs(Math.max(q.width(i), q.height(i)) - length) > 1) continue;
            if (q.color(i, 0) == 0xFFFFFFFF) white++;
            if (q.color(i, 0) == 0xFF000000) black++;
        }
        assertTrue(white > 0 && black > 0, "white for the dark, black for snow and sky, but found " + white + " and " + black + " for " + guide);
    }

    @Test
    void tabGoesPastTheHandleToTheToolsAndBack() {
        Open open = editor();
        java.util.List<String> way = new java.util.ArrayList<>();
        for (boolean shift : new boolean[] {false, true}) for (int i = 0; i < 16; i++) {
            open.stage.ui.shift(shift);
            open.stage.ui.key(Key.TAB, shift, false);
            open.stage.frame(open.stage.ui.now() + 1 / 60f);
            open.stage.frame(open.stage.ui.now() + 1 / 60f);
            way.add(open.stage.ui.focus());
        }
        assertFalse(way.contains("handle") || way.contains("game"), "it never rests where the keyboard can do nothing: " + way);
        assertTrue(way.contains("tool Smaller") && way.contains("tool Done"), "it reaches the tools: " + way);
        java.util.List<String> back = way.subList(16, 32);
        assertTrue(back.get(back.indexOf("tool Smaller") + 1).startsWith("element "), "and Shift goes back from them to the element: " + way);
    }

    @Test
    void theMenuKeyOpensWhatARightClickOpens() {
        Open open = editor();
        java.util.function.Consumer<Key> press = key -> {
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

    private static int white(odyssey.ui.Quads q, int wide, int tall) {
        int out = -1;
        for (int i = 0; i < q.count(); i++) if ((q.flags(i) & 7) == 0 && q.visible(i) && (q.color(i, 0) & 0xFFFFFF) == 0xFFFFFF && q.color(i, 0) >>> 24 > 200 && (wide == 0 || q.width(i) == wide) && (tall == 0 || q.height(i) == tall) && (wide + tall != 2 || q.width(i) + q.height(i) > 20)) out = i;
        assertTrue(out >= 0, "nothing white of " + wide + " by " + tall);
        return out;
    }

    private static void together(Open open, String what, boolean moves) {
        odyssey.ui.Quads q = open.stage.ui.quads;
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
