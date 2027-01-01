package odyssey.hud;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import odyssey.level.Quests;
import odyssey.net.Model;
import odyssey.settings.Settings;
import odyssey.ui.Icon;
import odyssey.ui.Kit;
import odyssey.ui.Motion;
import odyssey.ui.Paint;
import odyssey.ui.Theme;
import odyssey.ui.Thing;
import odyssey.ui.Type;

final class Pinned extends Element {
    private record Row(String id, Thing thing, String text, long done, long goal, double until) {
        double share() { return Math.min(1, done / (double) goal); }
        boolean over() { return until > 0; }
        String count() { return Quests.count(done, goal); }
    }

    static final int CODE = 6;
    static final double STAY = 10, BREATH = .1;
    private static final int LEFT = PAD + 16, LOW = PAD + 12, LEAST = 60, ROW = 14;
    private static final List<String> KINDS = List.of("daily", "weekly", "guild");
    private static final List<Row> EXAMPLE = List.of(new Row("", Thing.RAID, "Complete 4 guild raids", 3, 4, 0));
    private Model.Me seen;
    private List<String> wanted = List.of();
    private List<Row> rows = List.of();
    private boolean all;
    private double breath, expiry = Double.POSITIVE_INFINITY;

    Pinned() { super(CODE, "Quests", Thing.QUEST.mark, Settings.HUD_QUESTS); }

    @Override
    protected boolean look(Around now) {
        Model.Me me = Model.current().me();
        if (now.seconds < breath) return false;
        if (breath == 0 && me == seen && wanted == Tracked.kept() && all == Settings.HUD_QUESTS.get() && now.seconds < expiry) return false;
        seen = me;
        all = Settings.HUD_QUESTS.get();
        expiry = Double.POSITIVE_INFINITY;
        List<Row> next = me == null || me.quests() == null && me.cards() == null ? List.of() : choose(Quests.all(me), now.seconds);
        wanted = Tracked.kept();
        boolean changed = breath > 0 || !rows.equals(next);
        if (breath == 0 && rows.size() == 1 && next.size() == 1 && !rows.getFirst().id.equals(next.getFirst().id)) breath = now.seconds + BREATH;
        else breath = 0;
        rows = next;
        return changed;
    }

    private List<Row> choose(List<Model.Quest> quests, double time) {
        List<String> kept = Tracked.kept();
        List<Row> next = new ArrayList<>();
        Model.Quest first = null;
        boolean automatic = kept.isEmpty() && rows.size() == 1;
        for (Model.Quest quest : quests.stream().sorted(Comparator.comparingInt(q -> KINDS.indexOf(q.kind()) & 3)).toList()) {
            if (quest.id() == null || quest.text() == null || quest.goal() <= 0) continue;
            boolean chosen = all || kept.contains(quest.id());
            if (quest.open()) {
                if (first == null) first = quest;
                if (chosen) next.add(row(quest, 0));
            } else if (quest.complete() && (chosen || automatic)) {
                double until = until(quest.id(), time);
                if (time >= until) continue;
                next.add(row(quest, until));
                expiry = Math.min(expiry, until);
            }
        }
        if (!kept.isEmpty()) Tracked.retain(next.stream().map(Row::id).toList());
        if (next.isEmpty() && first != null) next.add(row(first, 0));
        return next;
    }

    private double until(String id, double time) {
        for (Row row : rows) if (row.id.equals(id)) return row.over() ? row.until : time + STAY;
        return 0;
    }

    private static Row row(Model.Quest quest, double until) {
        Model.Way other = quest.other();
        Row own = new Row(quest.id(), Quests.thing(quest.icon()), quest.text(), quest.done(), quest.goal(), until);
        if (other == null || other.text() == null || other.goal() <= 0) return own;
        Row second = new Row(own.id, own.thing, other.text(), other.done(), other.goal(), until);
        return second.share() > own.share() ? second : own;
    }

    @Override
    protected boolean empty() { return rows.isEmpty() || breath > 0; }

    @Override
    protected boolean waits() { return true; }

    @Override
    protected int pace() { return Motion.GLIDE; }

    private List<Row> told() { return rows.isEmpty() ? EXAMPLE : rows; }

    @Override
    protected void measure(Type type) {
        boolean compact = rows.size() > 1;
        wide = 0;
        for (Row row : told()) {
            int text = type.width(row.text, false) - 1, count = type.width(row.count(), false);
            wide = Math.max(wide, compact ? text + 6 + count : Math.max(text, LEAST + 5 + count));
        }
        wide = Math.clamp(LEFT + wide + PAD, 100, 220);
        tall = 2 * PAD + (compact ? ROW * rows.size() - 2 : 18);
    }

    @Override
    protected void paint(Paint p) {
        Theme t = p.theme;
        int green = t.icon(Icon.TICK.hue);
        boolean compact = rows.size() > 1;
        back(p);
        int y = PAD;
        for (Row row : told()) {
            int count = row.over() ? Icon.TICK.wide + 1 : p.width(row.count()), bar = wide - PAD - count - 5 - LEFT;
            int icon = y + ((compact ? 12 : 18) - row.thing.tall) / 2, line = compact ? y + 2 : PAD;
            p.part(row.id);
            p.outlined(() -> p.thing(row.thing, PAD + (12 - row.thing.wide) / 2, icon));
            text(p, row.text, LEFT, line, compact ? bar : wide - LEFT - PAD + 1, row.over() ? green : Theme.WHITE);
            if (!compact) {
                p.part("bar " + row.id);
                p.box(LEFT - 1, LOW - 1, bar + 2, Quests.BAR + 2).fill(t.night);
                Kit.meter(p, LEFT, LOW, bar, Quests.BAR, row.over() ? 1 : row.share(), row.over());
                if (!row.over() && row.done <= 0) p.box(LEFT, LOW, 0, Quests.BAR).fill(t.a);
            }
            p.part("count " + row.id);
            int top = compact ? line : LOW - 1;
            if (row.over()) mark(p, Icon.TICK, wide - PAD - Icon.TICK.wide, top + (7 - Icon.TICK.tall) / 2, green);
            else text(p, row.count(), wide - PAD - count + 1, top, count, t.soft);
            y += ROW;
        }
    }
}
