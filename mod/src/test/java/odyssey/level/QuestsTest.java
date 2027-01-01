package odyssey.level;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import odyssey.Screen;
import odyssey.net.Lists;
import odyssey.net.Model;
import odyssey.preview.Errands;
import odyssey.preview.Preview.Stage;
import odyssey.ui.Paint.Label;
import odyssey.ui.Thing;
import org.junit.jupiter.api.Test;

final class QuestsTest {
    private static final ZonedDateTime NOW = ZonedDateTime.parse("2026-12-28T20:00:00Z");
    private Errands all = Errands.day();
    private QuestsView view;
    private Stage stage;

    private static Lists.Event event(String id, String start, String end, boolean joined, Lists.Goal goal) { return new Lists.Event(id, "Boat race " + id, "raid", start, end, 40, 14, joined, false, false, goal); }

    private void open(boolean still) throws Exception {
        stage = Screen.stage(2, still);
        stage.ui.open(view = new QuestsView(all, all), 0);
    }

    private List<Label> labels(float now, boolean still) {
        stage.ui.frame(now, 960, 540, 2, still, true);
        return stage.ui.labels();
    }

    private List<String> texts(float now) { return labels(now, true).stream().map(Label::text).toList(); }

    private List<Quests.Group> groups() { return Quests.groups(all.now().data().me(), all.events(), all.guest(), NOW); }

    @Test
    void eventsThatAreStillToComeAreInOrder() {
        Lists.Event over = event("over", "2026-12-28T10:00:00Z", "2026-12-28T12:00:00Z", true, null), later = event("later", "2026-12-28T21:00:00Z", "2026-12-28T22:00:00Z", true, null),
            others = event("others", "2026-12-28T19:00:00Z", "2026-12-28T22:00:00Z", false, null), mine = event("mine", "2026-12-27T00:00:00Z", "2027-01-03T00:00:00Z", true, new Lists.Goal(78, 100)), broken = event("broken", "soon", null, true, null);
        assertEquals(List.of(mine, others, later), Quests.coming(new Lists.Events(List.of(over, later, others, mine, broken)), NOW.toInstant()));
        assertEquals("Today at 21:00", Quests.when(later, NOW));
        assertEquals("Ends in 2 h", Quests.when(others, NOW));
        assertEquals("Until Sunday", Quests.when(mine, NOW));
        assertEquals("Ends in 1 min", Quests.when(event("end", "2026-12-28T10:00:00Z", "2026-12-28T20:00:20Z", true, null), NOW));
    }

    @Test
    void everyStateOfTheServerHasItsRow() {
        all.quests(Errands.raids(2, "paid"), Errands.xp(950_000_000, "finished"), Errands.cave(0, "open"), Errands.week(5, 4, "paid"), Errands.guild(97, "settling"));
        List<Quest> daily = groups().getFirst().quests();
        assertEquals(List.of(Quest.State.OPEN, Quest.State.EARNED, Quest.State.DONE), daily.stream().map(Quest::state).toList(), "what is done comes last");
        assertEquals("Be around on 4 days", groups().get(1).quests().getFirst().told(), "the way that finished it");
        assertEquals(Quest.State.OPEN, groups().get(2).quests().getFirst().state(), "settling is not finished");
        assertEquals("Counting the last hours", groups().get(2).time());
        assertEquals("New ones in 4 h", groups().getFirst().time());
        assertEquals("Finish 8 world events", new Quest("w", Thing.CHEST, "Finish 8 world events", 8, 8, Quest.State.EARNED, 80, "Be around on 4 days", 4, 4, "", "", false).told());
    }

    @Test
    void aGuestSeesTheEventWithoutTheGoalOnlyMembersFill() {
        all.quests(Errands.cave(0, "open")).guest = true;
        all.events = new Lists.Events(List.of(event("e", "2026-12-28T19:00:00Z", null, true, new Lists.Goal(3, 5))));
        assertEquals(Thing.RAID, groups().getLast().quests().getFirst().thing());
        assertEquals(List.of(Thing.SHIP, Thing.EVENT), List.of(Thing.named("ship", Thing.EVENT), Thing.named("submarine", Thing.EVENT)), "a word from the server names the picture");
        assertEquals(0, groups().getLast().quests().getFirst().goal(), "a goal guests don't add to is not theirs");
    }

    @Test
    void guestsSeeTheirOwnGoalAndAlwaysJoinFirst() {
        all.quests(Errands.cave(0, "open")).guest = true;
        all.events = new Lists.Events(List.of(new Lists.Event("e", "Sailing", "ship", "2026-12-28T19:00:00Z", null,
            40, 14, false, true, false, new Lists.Goal(3, 5))));
        Quest race = groups().getLast().quests().getFirst();
        assertEquals(Thing.SHIP, race.thing());
        assertEquals(3, race.done());
        assertEquals(5, race.goal());
        assertEquals(Quest.State.JOIN, race.state());
    }

    @Test
    void membersOnlyNeedToJoinWhenRequired() throws Exception {
        all.quests().guest = false;
        all.events = new Lists.Events(List.of(event("e", "2026-12-28T19:00:00Z", null, false, null)));
        open(true);
        assertFalse(texts(1).contains("Join"));
        all.events = new Lists.Events(List.of(Errands.race(false)));
        assertTrue(texts(2).contains("Join"));
        all.events = new Lists.Events(List.of(Errands.race(true)));
        assertTrue(texts(3).contains("You're in"));
    }

    @Test
    void joiningAsksAndSaysWhyNot() throws Exception {
        open(true);
        stage.press("Boat race").press("Join");
        assertEquals(List.of("join e9"), all.asked);
        all.answer.accept("unavailable");
        assertTrue(texts(2).contains("Not available anymore"), texts(2).toString());
        all.answer.accept(null);
        assertFalse(texts(3).contains("Not available anymore"));
        all.events = new Lists.Events(List.of(Errands.race(true)));
        assertTrue(texts(4).contains("You're in"), texts(4).toString());
    }

    @Test
    void onlyAnUntouchedQuestCanBeSwapped() throws Exception {
        all = Errands.morning(false);
        open(true);
        stage.press("Earn 950M guild XP");
        assertFalse(texts(1).contains("Swap"), "it has been started");
        stage.press("Finish 3 world events").press("Swap");
        assertEquals(List.of("swap d4"), all.asked);
        all.answer.accept("swap_already_used");
        assertTrue(texts(2).contains("One swap a day"), texts(2).toString());
        all.standing(odyssey.net.Standing.UNREACHABLE, "As of 14:05");
        assertFalse(texts(3).contains("Swap"), "nothing to ask without a connection");
    }

    @Test
    void everyRefusalSaysWhy() {
        for (String code : List.of("unavailable", "slow_down", "not_owned", "already_owned", "offer_changed", "too_expensive", "no_access", "swap_already_used", "already_started", "quest_ended", "quest_unavailable", "no_other_activity"))
            assertNotEquals("That didn't work", odyssey.net.Asks.reason(code), code);
        assertEquals("That didn't work", odyssey.net.Asks.reason("future_code"));
    }

    private float at(float now, String text) { return labels(now, false).stream().filter(label -> label.text().equals(text)).findFirst().orElseThrow(() -> new AssertionError(text)).y(); }

    @Test
    void yesterdaysQuestsLeaveOnceTodaysAreThere() {
        List<Model.Quest> all = new ArrayList<>(Errands.night().now().data().me().quests());
        Quests.Group daily = Quests.groups(new Errands().quests(all.toArray(Model.Quest[]::new)).now().data().me(), null, false, NOW).getFirst();
        assertEquals(List.of("d1", "d2", "d3"), daily.quests().stream().map(Quest::id).toList());
        assertEquals("New ones in 4 h", daily.time());
        all.removeIf(quest -> quest.id().matches("d[123]"));
        daily = Quests.groups(new Errands().quests(all.toArray(Model.Quest[]::new)).now().data().me(), null, false, NOW).getFirst();
        assertEquals(List.of("d7", "d8", "d9"), daily.quests().stream().map(Quest::id).toList(), "they stay until there is something newer");
        assertEquals("Counting the last hours", daily.time());
    }
}
