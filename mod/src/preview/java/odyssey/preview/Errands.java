package odyssey.preview;

import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import odyssey.home.Door;
import odyssey.level.QuestsView;
import odyssey.net.Lists;
import odyssey.net.Model;
import odyssey.net.Standing;
import odyssey.report.ReportView;
import odyssey.ui.Thing;

public final class Errands implements QuestsView.Source, Door {
    private static final String MONDAY = "2027-01-04T00:00:00Z", LATER = "Counts a few minutes after you log out", SOON = "Counts within two minutes";
    private final Model.Access access = new Model.Access("member", "1", List.of(), null, null, null, null);
    public final List<String> asked = new ArrayList<>();
    public Consumer<String> answer;
    public ZonedDateTime time = ZonedDateTime.parse("2026-12-28T18:00:00Z");
    public Lists.Events events;
    public boolean guest;
    public int reads;
    private Now now = new Now(Standing.CONNECTED, new Model.Snapshot(access, Map.of(), null, 0), null, null);

    public static Model.Quest raids(long done, String state) { return new Model.Quest("d1", "daily", "raid", "Complete 2 guild raids", done, 2, null, null, "2026-12-29T00:00:00Z", state, 10, SOON); }
    public static Model.Quest xp(long done, String state) { return new Model.Quest("d2", "daily", "guild", "Earn 950M guild XP", done, 950_000_000, null, null, "2026-12-29T00:00:00Z", state, 10, SOON); }
    public static Model.Quest cave(long done, String state) { return new Model.Quest("d3", "daily", "cave", "Explore a cave", done, 1, null, null, "2026-12-29T00:00:00Z", state, 10, LATER); }
    public static Model.Quest week(long done, long days, String state) { return new Model.Quest("w1", "weekly", "world", "Finish 8 world events", done, 8, new Model.Way("Be around on 4 days", days, 4), null, MONDAY, state, 80, LATER); }
    public static Model.Quest guild(long done, String state) { return new Model.Quest("g1", "guild", "war", "Fight 100 wars together", done, 100, null, 12, MONDAY, state, 40, "Everyone who was active this week gets it"); }
    public static Lists.Event race(boolean joined) { return new Lists.Event("e9", "Boat race", "event", "2026-12-28T21:00:00Z", "2026-12-28T23:00:00Z", 40, 14, joined, false, true, null); }

    public static ReportView.Desk desk(boolean live) {
        return new ReportView.Desk() {
            @Override public List<ReportView.File> files() { return List.of(new ReportView.File("latest.log", "Game log", "1.2 MB", Thing.SCROLL), new ReportView.File("crash.txt", "Crash report", "Today at 14:31", Thing.CAMP)); }
            @Override public boolean live() { return live; }
            @Override public void send(String text, java.util.Set<String> names, Consumer<String> answer) { answer.accept(text.startsWith("No") ? "The report wasn't sent. Try again." : null); }
            @Override public void close() {}
        };
    }

    public static Errands day() {
        Errands all = new Errands().quests(raids(1, "open"), xp(310_000_000, "open"), cave(1, "paid"), week(5, 1, "open"), guild(78, "open"));
        all.events = new Lists.Events(List.of(race(false)));
        return all;
    }

    public static Model.Quest fresh(String id, String icon, String text, boolean swaps) { return new Model.Quest(id, "daily", icon, text, 0, 3, null, null, "2026-12-29T00:00:00Z", "open", 10, LATER, swaps ? true : null); }

    public static Errands morning(boolean swapped) {
        return new Errands().quests(xp(310_000_000, "open"), swapped ? fresh("d9", "dungeon", "Finish 3 dungeons", false) : fresh("d4", "world", "Finish 3 world events", true), fresh("d5", "cave", "Explore 3 caves", !swapped), week(5, 1, "open"), guild(78, "open"));
    }

    public static Errands over() { return new Errands().quests(raids(2, "paid"), xp(950_000_000, "finished"), cave(1, "paid"), week(5, 4, "paid"), guild(97, "settling")); }

    public static Errands night() {
        Errands all = new Errands().quests(raids(0, "open"), xp(0, "open"), cave(0, "open"), old("d7", "world", "Do 3 world events", 2, 3), old("d8", "dungeon", "Finish a dungeon", 0, 1), old("d9", "world", "Finish 2 world events", 1, 2), week(5, 1, "open"), guild(78, "open"));
        all.events = new Lists.Events(List.of(race(false)));
        return all;
    }

    private static Model.Quest old(String id, String icon, String text, long done, long goal) { return new Model.Quest(id, "daily", icon, text, done, goal, null, null, "2026-12-28T00:00:00Z", "settling", 10, null); }

    public static Errands visitor() {
        Errands all = new Errands().quests(cave(0, "open"), week(2, 3, "open"));
        all.guest = true;
        all.events = new Lists.Events(List.of(race(true)));
        return all;
    }

    public static Errands wordy() {
        Errands all = day();
        String more = "Bring forty baskets of river reeds to the old ferry before the evening bell";
        return all.quests(all.now.data().me().quests().stream().map(quest -> new Model.Quest(quest.id(), quest.kind(), quest.icon(), more, quest.done(), quest.goal(), quest.other(), quest.people(), quest.ends_at(), "open", quest.coins(), quest.note())).toArray(Model.Quest[]::new)).coins(123_456L);
    }

    public Errands quests(Model.Quest... quests) { return me(new Model.Me(34, 81_300L, 78_000L, 83_200L, 540L, null, null, null, Arrays.asList(quests), Map.of())); }

    private Errands coins(long coins) {
        Model.Me me = now.data().me();
        return me(new Model.Me(me.level(), me.xp(), me.from(), me.to(), coins, me.pay(), me.waiting(), me.cards(), me.quests(), me.look()));
    }

    public Errands me(Model.Me me) {
        now = now.next(now.standing(), new Model.Snapshot(access, Map.of(), me, 0), now.since(), null);
        return this;
    }

    public Errands standing(Standing standing, String since) {
        now = now.next(standing, now.data(), since, null);
        return this;
    }

    @Override
    public Lists.Events events() { return events; }

    @Override
    public void read() { reads++; }

    @Override
    public boolean guest() { return guest; }

    @Override
    public ZonedDateTime time() { return time; }

    @Override
    public void swap(String quest, Consumer<String> told) { ask("swap " + quest, told); }

    @Override
    public void join(String event, Consumer<String> told) { ask("join " + event, told); }

    private void ask(String what, Consumer<String> told) {
        asked.add(what);
        answer = told;
    }

    @Override
    public Now now() { return now; }

    @Override
    public Model.Account player() { return null; }

    @Override
    public boolean invited() { return false; }

    @Override
    public void open() {}

    @Override
    public void join() {}
}
