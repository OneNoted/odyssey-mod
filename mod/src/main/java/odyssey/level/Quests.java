package odyssey.level;

import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeParseException;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import odyssey.net.Lists;
import odyssey.net.Model;
import odyssey.ui.Thing;

public final class Quests {
    public record Group(String name, String time, List<Quest> quests) {}

    public static final int BAR = 5;

    private Quests() {}

    public static Thing thing(String icon) {
        return switch (icon == null ? "" : icon) {
            case "war" -> Thing.FIGHT;
            case "lootrun" -> Thing.CHEST;
            case "world" -> Thing.DISCOVERY;
            case "chat" -> Thing.MINIQUEST;
            case "presence" -> Thing.CAMP;
            default -> Thing.named(icon, Thing.QUEST);
        };
    }

    public static String count(long done, long goal) { return Amount.text(Math.min(done, goal)) + " / " + Amount.text(goal); }

    static List<Group> groups(Model.Me me, Lists.Events events, boolean guest, ZonedDateTime now) {
        List<Model.Quest> all = all(me);
        List<Group> out = new ArrayList<>();
        out.add(new Group("Daily", time(all, "daily", now), of(all, "daily")));
        out.add(new Group("Weekly", time(all, "weekly", now), of(all, "weekly")));
        out.add(new Group("Guild", time(all, "guild", now), of(all, "guild")));
        out.add(new Group("Events", "", events == null ? List.of() : coming(events, now.toInstant()).stream().map(event -> event(event, guest, now)).toList()));
        out.removeIf(group -> group.quests().isEmpty());
        return out;
    }

    public static List<Model.Quest> all(Model.Me me) { return me == null ? List.of() : me.quests() != null ? me.quests() : old(me); }

    private static List<Model.Quest> old(Model.Me me) {
        return me.cards() == null ? List.of() : me.cards().stream().map(card -> new Model.Quest(card.id(), "daily", card.icon(), card.text(), card.done(), card.goal(), null, null, null, card.complete() ? "finished" : "open", null, null)).toList();
    }

    private static List<Quest> of(List<Model.Quest> all, String kind) {
        boolean fresh = fresh(all, kind);
        return all.stream().filter(quest -> kind.equals(quest.kind()) && quest.text() != null && quest.goal() > 0 && !(fresh && settling(quest))).map(Quests::quest).sorted(Comparator.comparing(Quest::over)).toList();
    }

    private static boolean settling(Model.Quest quest) { return "settling".equals(quest.state()); }
    private static boolean fresh(List<Model.Quest> all, String kind) { return all.stream().anyMatch(quest -> kind.equals(quest.kind()) && !settling(quest)); }

    private static Quest quest(Model.Quest quest) {
        Quest.State state = quest.paid() ? Quest.State.EARNED : quest.complete() ? Quest.State.DONE : Quest.State.OPEN;
        Model.Way other = quest.other();
        return new Quest(quest.id(), thing(quest.icon()), quest.text(), quest.done(), quest.goal(), state, quest.coins() == null ? 0 : quest.coins(), other == null ? "" : other.text(), other == null ? 0 : other.done(), other == null ? 0 : other.goal(), "", "", state == Quest.State.OPEN && Boolean.TRUE.equals(quest.can_swap()));
    }

    private static Quest event(Lists.Event event, boolean guest, ZonedDateTime now) {
        boolean showGoal = event.goal() != null && event.goal().goal() > 0 && (!guest || event.individual());
        Quest.State state = event.joined() ? Quest.State.JOINED : guest || event.must_join() ? Quest.State.JOIN : Quest.State.COUNTS;
        return new Quest(event.id(), Thing.named(event.icon(), Thing.EVENT), event.text(), showGoal ? event.goal().done() : 0, showGoal ? event.goal().goal() : 0, state, event.pay(), "", 0, 0, when(event, now), event.people() + " going", false);
    }

    static List<Lists.Event> coming(Lists.Events all, Instant now) {
        return all.events().stream().filter(event -> event.text() != null && at(event.starts_at()) != null && (at(event.ends_at()) == null || at(event.ends_at()).isAfter(now))).sorted(Comparator.comparing(event -> at(event.starts_at()))).toList();
    }

    private static Instant at(String time) {
        try {
            return time == null ? null : Instant.parse(time);
        } catch (DateTimeParseException broken) {
            return null;
        }
    }

    static String when(Lists.Event event, ZonedDateTime now) {
        Instant start = at(event.starts_at()), end = at(event.ends_at());
        if (start.isAfter(now.toInstant())) return (start.atZone(now.getZone()).toLocalDate().equals(now.toLocalDate()) ? "Today at " : "") + News.when(event.starts_at(), now);
        return end == null ? "On now" : ends("Until", end, now);
    }

    private static String time(List<Model.Quest> all, String kind, ZonedDateTime now) {
        List<Model.Quest> these = all.stream().filter(quest -> kind.equals(quest.kind())).toList();
        if (!these.isEmpty() && !fresh(all, kind)) return "Counting the last hours";
        Instant end = these.stream().map(quest -> at(quest.ends_at())).filter(time -> time != null && time.isAfter(now.toInstant())).min(Comparator.naturalOrder()).orElse(null);
        return end == null ? "" : ends(kind.equals("daily") ? "New ones" : "Until", end, now);
    }

    private static String ends(String what, Instant end, ZonedDateTime now) {
        long minutes = Math.max(1, Duration.between(now.toInstant(), end).toMinutes());
        if (minutes < 1440) return (what.equals("Until") ? "Ends" : what) + " in " + (minutes < 60 ? minutes + " min" : minutes / 60 + " h");
        return what + " " + end.atZone(now.getZone()).getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.ENGLISH);
    }
}
