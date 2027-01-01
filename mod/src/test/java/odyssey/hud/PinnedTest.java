package odyssey.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import odyssey.Screen;
import odyssey.net.Model;
import odyssey.preview.Errands;
import odyssey.preview.Preview.Stage;
import odyssey.settings.Settings;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class PinnedTest {
    private final Hud hud = new Hud(null);
    private final Around now = new Around();
    private final Stage stage = Screen.stage(2, true);

    PinnedTest() {
        stage.ui.calm();
        stage.ui.open(new HudView(hud, stage.yard), 0);
        hud.tick(now);
    }

    @AfterEach
    void forget() {
        OnDisk.close();
        Tracked.all(false);
        Model.reset();
    }

    private static void send(Model.Quest... quests) { Model.accept(new Errands().quests(quests).now().data().me()); }

    private String shown() {
        now.seconds += .05;
        hud.tick(now);
        now.seconds += Pinned.BREATH;
        hud.tick(now);
        return Screen.told(stage, (float) now.seconds);
    }

    @Test
    void theNextOneIsDailyThenWeeklyThenGuildThenNothing() {
        hud.set(hud.layout().with(Pinned.CODE, hud.layout().get(Pinned.CODE).shown(true)));
        send(Errands.guild(9, "open"), Errands.week(3, 1, "open"), Errands.raids(1, "open"));
        assertEquals("Complete 2 guild raids|1 / 2", shown());
        send(Errands.guild(9, "open"), Errands.week(3, 1, "open"), Errands.raids(2, "finished"));
        assertEquals("Complete 2 guild raids", shown());
        now.seconds += Pinned.STAY;
        assertEquals("Finish 8 world events|3 / 8", shown());
        send(Errands.guild(9, "open"));
        assertEquals("Fight 100 wars together|9 / 100", shown(), "one that left the list doesn't stay");
        send(Errands.guild(100, "paid"));
        assertEquals("Fight 100 wars together", shown());
        now.seconds += Pinned.STAY;
        assertEquals("", shown(), "nothing is left to do");
        send(Errands.guild(100, "paid"), Errands.cave(0, "open"));
        assertEquals("Explore a cave|0 / 1", shown(), "until something new comes");
    }

    @Test
    void choosingASecondQuestKeepsTheFirst() {
        send(Errands.guild(9, "open"), Errands.raids(1, "open"), Errands.cave(0, "open"));
        Tracked.toggle("g1");
        Tracked.toggle("d1");
        assertEquals("Complete 2 guild raids|1 / 2|Fight 100 wars together|9 / 100", shown());
        Tracked.toggle("d1");
        assertEquals("Fight 100 wars together|9 / 100", shown());
        Tracked.toggle("g1");
        assertEquals("", shown());
        assertFalse(hud.layout().get(Pinned.CODE).shown());
    }

    @Test
    void eachFinishStaysForTenSecondsThenTheNextQuestTakesOver() {
        Tracked.toggle("d1");
        Tracked.toggle("g1");
        send(Errands.raids(1, "open"), Errands.guild(99, "open"), Errands.cave(0, "open"));
        shown();
        send(Errands.raids(2, "finished"), Errands.guild(99, "open"), Errands.cave(0, "open"));
        assertEquals("Complete 2 guild raids|Fight 100 wars together|99 / 100", shown());
        now.seconds += 5;
        send(Errands.raids(2, "paid"), Errands.guild(100, "finished"), Errands.cave(0, "open"));
        assertEquals("Complete 2 guild raids|Fight 100 wars together", shown());
        now.seconds += 5;
        assertEquals("Fight 100 wars together", shown());
        now.seconds += 5;
        assertEquals("Explore a cave|0 / 1", shown());
        assertTrue(Tracked.kept().isEmpty());
    }

    @Test
    void showAllIncludesNewQuestsAndSkipsOldFinishes() {
        var page = Screen.stage(2, true).quests(Errands.day()).press("Finish 8 world events");
        page.press("Show on HUD").press("Show all");
        assertTrue(Tracked.kept().isEmpty());
        send(Errands.week(3, 1, "open"), Errands.raids(2, "paid"));
        assertEquals("Finish 8 world events|3 / 8", shown());
        send(Errands.week(3, 1, "open"), Errands.cave(0, "open"));
        assertEquals("Explore a cave|0 / 1|Finish 8 world events|3 / 8", shown());
        page.press("Hide all from HUD");
        assertEquals("", shown());
        assertFalse(Settings.HUD_QUESTS.get());
    }

    @Test
    void showingOneInAHiddenLayoutStartsFresh() {
        Tracked.toggle("g1");
        hud.slot(2);
        assertFalse(Tracked.has("g1"));
        Tracked.toggle("d1");
        send(Errands.guild(9, "open"), Errands.raids(1, "open"));
        assertEquals("Complete 2 guild raids|1 / 2", shown());
        Tracked.all(true);
        hud.set(hud.layout().with(Pinned.CODE, hud.layout().get(Pinned.CODE).shown(false)));
        assertFalse(Tracked.all());
        Tracked.toggle("g1");
        assertEquals("Fight 100 wars together|9 / 100", shown());
        assertFalse(Settings.HUD_QUESTS.get());
    }

    private static Hud read(Path file) {
        Hud hud = OnDisk.open(file);
        hud.flush();
        hud.tick(new Around());
        return hud;
    }

    @Test
    void oldAndNewFilesRememberTheChoices(@TempDir Path folder) throws IOException {
        Path file = folder.resolve("hud.txt");
        Files.writeString(file, "quest\td3");
        Hud saved = read(file);
        assertEquals(List.of("d3"), Tracked.kept());
        assertFalse(saved.layout().get(Pinned.CODE).shown(), "hidden at first");
        Tracked.toggle("d3");
        Tracked.toggle("d1");
        saved.flush();
        assertTrue(Files.readAllLines(file).contains("quest\td3\td1"));
        OnDisk.close();
        Tracked.load(List.of());
        Hud again = read(file);
        assertTrue(again.layout().get(Pinned.CODE).shown());
        assertEquals(List.of("d3", "d1"), Tracked.kept());
        send(Errands.raids(1, "open"));
        again.tick(now);
        assertEquals(List.of("d1"), Tracked.kept(), "a swapped quest leaves at once");
    }

    @Test
    void choosingBeforeTheFileIsReadKeepsTheSavedLayout(@TempDir Path folder) throws IOException {
        Path file = folder.resolve("hud.txt");
        Layout first = hud.layout(), mine = first.with(2, new Place(2, 2, 40, 40, 150, true));
        Files.write(file, Keeper.lines(new History.State(0, List.of(mine, first, first)), List.of()));
        Hud saved = OnDisk.open(file);
        Tracked.toggle("d1");
        saved.flush();
        saved.tick(new Around());
        assertEquals(mine.get(2), saved.layout().get(2));
        assertTrue(saved.layout().get(Pinned.CODE).shown());
        assertTrue(Tracked.has("d1"));
    }
}
