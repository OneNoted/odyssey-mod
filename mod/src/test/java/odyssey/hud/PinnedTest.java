package odyssey.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import odyssey.net.Model;
import odyssey.preview.Errands;
import odyssey.preview.Letters;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class PinnedTest {
    private final Pinned element = new Pinned();
    private final Around now = new Around();

    @BeforeEach
    @AfterEach
    void forget() {
        OnDisk.close();
        Tracked.keep(null);
        Tracked.shown(false);
        Model.reset();
    }

    private static void send(Model.Quest... quests) { Model.accept(new Model.Me(null, null, null, null, null, null, null, null, List.of(quests), null)); }

    private String shown() throws IOException {
        now.seconds += .05;
        element.look(now);
        now.seconds += Pinned.BREATH;
        element.look(now);
        if (element.empty()) return "";
        StringBuilder out = new StringBuilder();
        element.size(new odyssey.ui.Type() {
            private final odyssey.ui.Type letters = Letters.own();

            @Override
            public int width(String text, boolean bold) {
                out.append(text).append('|');
                return letters.width(text, bold);
            }

            @Override
            public boolean shape(String text, boolean bold, Glyphs to) { return letters.shape(text, bold, to); }
        }, 0);
        return out.toString();
    }

    @Test
    void thePinnedQuestStaysInView() throws IOException {
        send(Errands.raids(1, "open"), Errands.cave(0, "open"), Errands.week(3, 1, "open"));
        assertEquals("Complete 2 guild raids|1 / 2|", shown(), "without a choice it's the first open one");
        Tracked.keep("d3");
        assertEquals("Explore a cave|0 / 1|", shown());
        send(Errands.raids(1, "open"), Errands.cave(4, "paid"));
        assertEquals("Explore a cave|1 / 1|", shown(), "finished, and never more than the goal");
        now.seconds += Pinned.STAY - 1;
        assertEquals("Explore a cave|1 / 1|", shown(), "it stays for a moment");
        assertEquals("d3", Tracked.kept());
        now.seconds += 1;
        assertEquals("Complete 2 guild raids|1 / 2|", shown(), "then the next open one takes its place");
        assertEquals("", Tracked.kept(), "and the choice is forgotten");
    }

    @Test
    void theNextOneIsDailyThenWeeklyThenGuildThenNothing() throws IOException {
        send(Errands.guild(9, "open"), Errands.week(3, 1, "open"), Errands.raids(1, "open"));
        assertEquals("Complete 2 guild raids|1 / 2|", shown());
        send(Errands.guild(9, "open"), Errands.week(3, 1, "open"), Errands.raids(2, "finished"));
        assertEquals("Complete 2 guild raids|2 / 2|", shown());
        now.seconds += Pinned.STAY;
        assertEquals("Finish 8 lootruns|3 / 8|", shown());
        send(Errands.guild(9, "open"));
        assertEquals("Fight 100 wars together|9 / 100|", shown(), "one that left the list doesn't stay");
        send(Errands.guild(100, "paid"));
        assertEquals("Fight 100 wars together|100 / 100|", shown());
        now.seconds += Pinned.STAY;
        assertEquals("", shown(), "nothing is left to do");
        send(Errands.guild(100, "paid"), Errands.cave(0, "open"));
        assertEquals("Explore a cave|0 / 1|", shown(), "until something new comes");
    }

    @Test
    void theOldOneIsGoneBeforeTheNewOneComes() throws IOException {
        send(Errands.raids(1, "open"), Errands.cave(0, "open"));
        assertEquals("Complete 2 guild raids|1 / 2|", shown());
        Tracked.keep("d3");
        assertTrue(element.look(now) && element.empty(), "first it fades out");
        assertFalse(element.look(now), "then there's a breath");
        now.seconds += Pinned.BREATH;
        assertTrue(element.look(now) && !element.empty(), "and the next one fades in");
        assertFalse(element.look(now));
    }

    @Test
    void aChosenQuestIsNotForgottenBeforeTheServerSpeaks() throws IOException {
        Tracked.keep("d3");
        assertEquals("", shown());
        Model.accept(new Model.Me(4, 0L, 0L, 1L, 0L, 0, 0, null, null, null));
        assertEquals("", shown());
        assertEquals("d3", Tracked.kept());
        send(Errands.raids(1, "open"), Errands.cave(0, "open"));
        assertEquals("Explore a cave|0 / 1|", shown());
        send(Errands.raids(1, "open"));
        assertEquals("Complete 2 guild raids|1 / 2|", shown(), "a new day, a new quest");
        assertEquals("", Tracked.kept());
    }

    @Test
    void theWayThatIsFurtherAlongShows() throws IOException {
        Tracked.keep("w1");
        send(Errands.week(3, 1, "open"));
        assertEquals("Finish 8 lootruns|3 / 8|", shown());
        send(Errands.week(3, 3, "open"));
        assertEquals("Be around on 4 days|3 / 4|", shown());
    }

    private static Hud read(Path file) {
        Hud hud = OnDisk.open(file);
        hud.flush();
        hud.tick(new Around());
        return hud;
    }

    @Test
    void choosingShowsItAndIsRemembered(@TempDir Path folder) throws IOException {
        Path file = folder.resolve("hud.txt");
        Hud hud = read(file);
        assertFalse(hud.layout().get(Pinned.CODE).shown(), "hidden at first");
        Tracked.keep("d3");
        assertTrue(hud.layout().get(Pinned.CODE).shown());
        assertEquals("d3", Tracked.id());
        hud.flush();
        assertTrue(Files.readAllLines(file).contains("quest\td3"));
        Tracked.listen(on -> {});
        Tracked.keep(null);
        Hud again = read(file);
        assertTrue(again.layout().get(Pinned.CODE).shown());
        assertEquals("d3", Tracked.id(), "after a restart");
        again.set(again.layout().with(Pinned.CODE, again.layout().get(Pinned.CODE).shown(false)));
        again.tick(new Around());
        assertEquals("", Tracked.id(), "hidden in the editor, so the page doesn't mark it");
        Tracked.keep(null);
        assertFalse(again.layout().get(Pinned.CODE).shown());
    }

    @Test
    void choosingBeforeTheFileIsReadKeepsTheSavedLayout(@TempDir Path folder) throws IOException {
        Path file = folder.resolve("hud.txt");
        Layout first = new Hud(null).layout(), mine = first.with(2, new Place(2, 2, 40, 40, 150, true));
        Files.write(file, Keeper.lines(new History.State(0, List.of(mine, first, first)), List.of()));
        Hud hud = OnDisk.open(file);
        Tracked.keep("d1");
        hud.flush();
        hud.tick(new Around());
        assertEquals(mine.get(2), hud.layout().get(2));
        assertTrue(hud.layout().get(Pinned.CODE).shown());
        assertEquals("d1", Tracked.id());
    }

    private static final class Drawn {
        private final odyssey.preview.Preview.Stage stage;
        private final Hud hud = new Hud(null);

        Drawn() throws IOException {
            stage = new odyssey.preview.Preview.Stage(Letters.own(), 2, 0xFF4F7DF3, 0xFFC4D7FF, false);
            stage.ui.calm();
            stage.ui.open(new HudView(hud, new HudView.Outside() {
                @Override
                public List<Box> taken() { return List.of(); }

                @Override
                public int scale() { return 2; }

                @Override
                public void done() {}

                @Override
                public void settings(String about) {}
            }), 0);
        }

        void to(double seconds) {
            Around now = new Around();
            now.seconds = seconds;
            hud.tick(now);
            stage.frame((float) seconds);
        }

        float moving(double seconds) {
            float most = 0;
            for (int i = 0; i < stage.ui.quads.count(); i++) most = Math.max(most, grown(i, seconds));
            return most;
        }

        private float grown(int i, double seconds) {
            int at = i * odyssey.ui.Quads.BYTES;
            if (stage.ui.quads.data().getInt(at + 20) >>> 24 == 0 || seconds - stage.ui.quads.data().getFloat(at + 16) > .24) return 0;
            return Math.abs((short) stage.ui.quads.data().getInt(at + 28) / 8f);
        }
    }

    @Test
    void theBarGrowsButNeverFromAnotherQuest() throws IOException {
        Drawn drawn = new Drawn();
        send(Errands.raids(0, "open"), Errands.week(3, 1, "open"));
        Tracked.keep("d1");
        drawn.to(1);
        drawn.to(2);
        send(Errands.raids(1, "open"), Errands.week(3, 1, "open"));
        drawn.to(3);
        assertTrue(drawn.moving(3) > 20, "it grows from nothing");
        drawn.to(4);
        send(Errands.raids(2, "finished"), Errands.week(3, 1, "open"));
        drawn.to(5);
        assertTrue(drawn.moving(5) > 20, "and on to the end");
        drawn.to(6);
        drawn.to(5 + Pinned.STAY);
        for (double t = 5 + Pinned.STAY + .05; t < 6 + Pinned.STAY; t += .05) {
            drawn.to(t);
            assertEquals(0, drawn.moving(t), "the next one takes nothing over from it");
        }
        assertEquals("Finish 8 lootruns|3 / 8|", shown());
    }
}
