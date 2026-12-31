package odyssey.hud;


import java.util.ArrayList;
import java.util.List;
import odyssey.settings.Settings;
import odyssey.ui.Icon;
import odyssey.ui.Paint;
import odyssey.ui.Theme;
import odyssey.ui.Type;

final class Shopping extends Element {
    private record Row(String left, String right, boolean head, boolean done) {}

    private static final int ROW = 10;
    private List<Row> rows = List.of();
    private List<Goals.Goal> ready = List.of(), seen;
    private java.util.Map<String, Integer> carried;
    private boolean all;

    Shopping() { super(2, "Shopping list", Icon.LINES, Settings.HUD_DONE); }

    @Override
    protected boolean look(Around now) {
        List<Goals.Goal> goals = Goals.all();
        if (goals == seen && now.carried == carried && all == Settings.HUD_DONE.get()) return false;
        boolean first = seen == null || carried == null;
        seen = goals;
        carried = now.carried;
        all = Settings.HUD_DONE.get();
        List<Row> next = new ArrayList<>();
        List<Goals.Goal> full = new ArrayList<>();
        for (Goals.Goal goal : goals) {
            boolean whole = true, itself = goal.needs().size() == 1 && goal.needs().getFirst().name().equals(goal.name());
            int at = next.size();
            String count = "";
            for (Goals.Need need : goal.needs()) {
                int have = carried.getOrDefault(Goals.plain(need.name()), 0);
                boolean done = have >= need.count();
                whole &= done;
                String some = Math.min(have, 9999) + " of " + need.count();
                if (itself) count = done ? "" : some;
                else if (all || !done) next.add(new Row(need.name(), some, false, done));
            }
            next.add(at, new Row(goal.name(), count, true, whole));
            if (!whole) continue;
            full.add(goal);
            if (!first && !ready.contains(goal)) Notices.finished(goal.name());
        }
        ready = full;
        if (next.equals(rows)) return false;
        rows = next;
        return true;
    }

    @Override
    protected boolean empty() { return rows.isEmpty(); }

    @Override
    protected boolean helps() { return true; }

    @Override
    protected void measure(Type type) {
        wide = 0;
        for (Row row : rows) wide = Math.max(wide, type.width(row.left, false) + (row.right.isEmpty() ? -1 : 9 + type.width(row.right, false)) + (row.head && row.done ? 10 : 0));
        wide = Math.clamp(wide + 2 * PAD, 80, 200);
        tall = rows.size() * ROW - 3 + 2 * PAD;
    }

    @Override
    protected void paint(Paint p) {
        Theme t = p.theme;
        back(p);
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            int y = PAD + i * ROW, end = row.done ? 0 : p.width(row.right), color = row.done ? t.icon(Icon.TICK.hue) : row.head ? Theme.WHITE : t.soft;
            p.part(i);
            text(p, row.left, PAD, y, wide - 2 * PAD - (end > 0 ? end + 4 : row.done ? 10 : 0), color);
            if (end > 0) text(p, row.right, wide - PAD - end + 1, y, end, Theme.WHITE);
            else if (row.done) mark(p, Icon.TICK, wide - PAD - Icon.TICK.wide, y + (7 - Icon.TICK.tall) / 2, color);
        }
    }
}
