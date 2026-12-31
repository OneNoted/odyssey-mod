package odyssey.level;

import static odyssey.ui.Color.alpha;

import java.util.Locale;
import java.util.function.Supplier;
import odyssey.Brand;
import odyssey.home.Door;
import odyssey.home.Where;
import odyssey.ui.Icon;
import odyssey.ui.Node;
import odyssey.ui.Paint;
import odyssey.ui.Parts;
import odyssey.ui.Kit;
import odyssey.ui.Theme;
import odyssey.ui.Ui;

public final class LevelView implements Ui.View {
    private static final String ROW = "body ";
    private static final int BODIES = 6, NODE = 9, SPACE = 4;
    private final Supplier<Progress> source;
    private final Door door;
    private Progress shown;
    private Door.Now now;
    private int pick = -1;

    public LevelView(Supplier<Progress> source, Door door) {
        this.source = source;
        this.door = door;
    }

    @Override
    public String title() { return "Level"; }

    @Override
    public boolean stale() { return shown != source.get() || now != door.now(); }

    @Override
    public Node build(Ui ui) {
        shown = source.get();
        now = door.now();
        Parts parts = new Parts(ui);
        if (shown == null || shown.level() == null) return parts.page(null, Where.instead(ui, door, shown == null, new Where("Levels aren't on yet", "")), null);
        if (ui.focus().startsWith(ROW)) pick = Integer.parseInt(ui.focus().substring(ROW.length()));
        int mine = Show.tier(shown.level()), chosen = pick < 0 ? mine : pick;
        Node foot = Where.foot(ui, door);
        int tall = Math.min(ui.roomy() ? 52 : 32, (Math.max(240, ui.high()) - Kit.HEAD - Kit.MARGIN - (foot == null ? 5 : 22) - 10) / BODIES);
        Node[] rows = new Node[BODIES];
        for (int tier = 0; tier < rows.length; tier++) rows[tier] = row(ui, parts, tier, mine, tier == chosen, tall);
        for (int tier = 0; tier < rows.length; tier++) Kit.open(ui, rows[tier], tier == chosen);
        Node list = Node.column();
        for (int tier = BODIES - 1; tier >= 0; tier--) list.with(rows[tier]);
        Node rail = Node.stack().width(NODE);
        Node climb = Node.row(rail.paint(p -> climb(p, rail, rows)), list.fill()).gap(ui.roomy() ? 14 : 10).fill();
        return parts.page(null, Node.row(Node.column(side(ui, parts, chosen, mine)).center().width(ui.roomy() ? 270 : 180), climb).gap(ui.roomy() ? 20 : 10).center().grow(1), foot);
    }

    private void climb(Paint p, Node at, Node[] rows) {
        Theme t = p.theme;
        int mine = Show.tier(shown.level());
        for (int tier = 0; tier < BODIES; tier++) {
            int y = rows[tier].top() - at.top() + rows[tier].height() / 2 - NODE / 2;
            boolean done = tier <= mine;
            p.box(1, y, NODE - 2, NODE).fill(done ? t.b : t.line);
            p.box(0, y + 1, NODE, NODE - 2).fill(done ? t.b : t.line);
            p.box(2, y + 2, NODE - 4, NODE - 4).fill(done ? Theme.WHITE : t.night);
            if (tier == BODIES - 1) continue;
            int low = y - SPACE, tall = low - (rows[tier + 1].top() - at.top() + rows[tier + 1].height() / 2 + NODE / 2 + 1 + SPACE);
            double way = tier < mine ? 1 : tier > mine ? 0 : (shown.level() - first(mine) + shown.share()) / (first(tier + 1) - first(mine));
            int full = (int) Math.round(tall * way);
            p.box(2, low - tall, NODE - 4, tall).fill(t.contrast ? t.track : alpha(Theme.WHITE, .14));
            p.box(2, low - full, NODE - 4, full).fill(t.b, t.a);
        }
    }

    private Node side(Ui ui, Parts parts, int tier, int mine) {
        int size = ui.roomy() ? 132 : 88, orbit = ui.roomy() ? 178 : 118, left = first(tier) - shown.level();
        String level = "Level " + (tier == mine ? shown.level() : first(tier));
        String more = tier == mine ? String.format(Locale.ROOT, "%,d XP to go", shown.left()) : tier < mine ? "Reached" : levels(left) + " to go";
        Node body = Node.stack(tier == mine ? parts.orbit(orbit, shown.share()) : null, parts.body(tier, size, orbit, 1)).center().size(orbit, orbit).yields();
        return Node.column(body, Node.text(level, Theme.WHITE).scale(ui.roomy() ? 3 : 2), Node.text(more, ui.theme().bare)).center().gap(8).says(level, "Level", "", more);
    }

    private Node row(Ui ui, Parts parts, int tier, int mine, boolean on, int tall) {
        Theme t = ui.theme();
        String level = "Level " + first(tier), more = tier == mine ? "You" : tier < mine ? "Reached" : "in " + levels(first(tier) - shown.level());
        Node state = tier > mine && shown.coins() != null && Brand.MILESTONE > 0 ? Kit.edels(ui, first(tier) * Brand.MILESTONE, "+", t.soft, tier == mine + 1 ? 1 : .6) : tier < mine ? Node.stack().size(Icon.TICK.wide, Icon.TICK.tall).paint(p -> p.mark(Icon.TICK, 0, 0, t.icon(Icon.TICK.hue))) : Node.text(more, tier != mine ? t.quiet : t.contrast ? Theme.WHITE : t.b);
        return Node.row(parts.body(tier, ui.roomy() ? 38 : 24, tall, tier > mine ? .5f : 1), Node.text(level, on ? Theme.WHITE : tier > mine ? t.quiet : t.soft), Node.space(), state).gap(12).pad(ui.roomy() ? 15 : 9, 0).center().height(tall).fill()
            .key(ROW + tier).says(level, "Level", more, "").act(() -> pick = tier);
    }

    private static int first(int tier) { return Math.max(1, tier * 10); }
    private static String levels(int count) { return count + (count == 1 ? " level" : " levels"); }
}
