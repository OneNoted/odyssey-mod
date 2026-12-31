package odyssey.hud;

import java.util.Comparator;
import java.util.List;
import odyssey.level.Quests;
import odyssey.net.Model;
import odyssey.ui.Icon;
import odyssey.ui.Motion;
import odyssey.ui.Paint;
import odyssey.ui.Parts;
import odyssey.ui.Theme;
import odyssey.ui.Thing;
import odyssey.ui.Type;

final class Pinned extends Element {
    private record Row(Thing thing, String text, long done, long goal, boolean over) {
        double share() { return Math.min(1, done / (double) goal); }
    }

    static final int CODE = 6;
    static final double STAY = 10, BREATH = .1;
    private static final int LEFT = PAD + 16, LOW = PAD + 12, LEAST = 60;
    private static final List<String> KINDS = List.of("daily", "weekly", "guild");
    private static final Row EXAMPLE = new Row(Thing.RAID, "Complete 4 guild raids", 3, 4, false);
    private Model.Me seen;
    private String wanted = "", on = "", shown = "";
    private double until, breath;
    private Row row, next;

    Pinned() { super(CODE, "Quest", Thing.QUEST.mark); }

    @Override
    protected boolean look(Around now) {
        Model.Me me = Model.current().me();
        String kept = Tracked.kept();
        if (me == seen && kept.equals(wanted) && breath == 0 && (until == 0 || now.seconds < until)) return false;
        seen = me;
        Model.Quest quest = me == null || me.quests() == null && me.cards() == null ? null : choose(Quests.all(me), kept, now.seconds);
        wanted = Tracked.kept();
        Row wants = quest == null ? null : row(quest);
        if (breath > 0) {
            next = wants;
            if (now.seconds < breath) return false;
            breath = 0;
        } else if (row != null && wants != null && !on.equals(shown)) {
            next = wants;
            row = null;
            breath = now.seconds + BREATH;
            return true;
        }
        next = null;
        shown = on;
        if (wants == null ? row == null : wants.equals(row)) return false;
        row = wants;
        return true;
    }

    private Model.Quest choose(List<Model.Quest> all, String kept, double time) {
        if (!kept.isEmpty() && !kept.equals(on)) {
            on = kept;
            until = 0;
        }
        for (Model.Quest quest : all) if (on.equals(quest.id()) && usable(quest)) {
            if (!quest.complete()) {
                until = 0;
                if (kept.equals(on)) return quest;
            } else {
                if (until == 0) until = time + STAY;
                if (time < until) return quest;
            }
        }
        until = 0;
        if (!kept.isEmpty()) Tracked.forget();
        Model.Quest first = all.stream().filter(quest -> quest.open() && usable(quest)).min(Comparator.comparingInt(quest -> KINDS.indexOf(quest.kind()) & 3)).orElse(null);
        on = first == null || first.id() == null ? "" : first.id();
        return first;
    }

    private static boolean usable(Model.Quest quest) { return quest.text() != null && quest.goal() > 0; }

    private static Row row(Model.Quest quest) {
        Model.Way other = quest.other();
        Row own = new Row(Quests.thing(quest.icon()), quest.text(), quest.done(), quest.goal(), quest.complete());
        if (other == null || other.text() == null || other.goal() <= 0) return own;
        Row second = new Row(own.thing, other.text(), other.done(), other.goal(), own.over);
        return second.share() > own.share() ? second : own;
    }

    @Override
    protected boolean empty() { return row == null; }

    @Override
    protected boolean waits() { return true; }

    @Override
    protected int pace() { return Motion.GLIDE; }

    private Row told() { return row != null ? row : next != null ? next : EXAMPLE; }
    private static String count(Row now) { return Quests.count(now.done, now.goal); }

    @Override
    protected void measure(Type type) {
        Row now = told();
        wide = Math.clamp(LEFT + Math.max(type.width(now.text, false) - 1, LEAST + 5 + type.width(count(now), false)) + PAD, 100, 220);
        tall = 2 * PAD + 18;
    }

    @Override
    protected void paint(Paint p) {
        Theme t = p.theme;
        Row now = told();
        int green = t.icon(Icon.TICK.hue), count = now.over ? Icon.TICK.wide + 1 : p.width(count(now)), bar = wide - PAD - count - 5 - LEFT;
        back(p);
        p.part(now.text);
        p.outlined(() -> p.thing(now.thing, PAD + (12 - now.thing.wide) / 2, (tall - now.thing.tall) / 2));
        text(p, now.text, LEFT, PAD, wide - LEFT - PAD + 1, now.over ? green : Theme.WHITE);
        p.part("bar " + now.text);
        p.box(LEFT - 1, LOW - 1, bar + 2, Quests.BAR + 2).fill(BLACK);
        Parts.meter(p, LEFT, LOW, bar, Quests.BAR, now.over ? 1 : now.share(), now.over);
        if (!now.over && now.done <= 0) for (int i = 0; i < 2; i++) p.box(LEFT, LOW, 0, Quests.BAR).fill(t.a);
        p.part("count " + now.text);
        if (now.over) mark(p, Icon.TICK, wide - PAD - Icon.TICK.wide, LOW + (Quests.BAR - Icon.TICK.tall) / 2, green);
        else text(p, count(now), wide - PAD - count + 1, LOW - 1, count, t.soft);
    }
}
