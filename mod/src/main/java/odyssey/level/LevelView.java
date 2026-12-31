package odyssey.level;

import java.util.Locale;
import java.util.function.Supplier;
import odyssey.home.Door;
import odyssey.home.Where;
import odyssey.ui.Icon;
import odyssey.ui.Node;
import odyssey.ui.Parts;
import odyssey.ui.Theme;
import odyssey.ui.Ui;

public final class LevelView implements Ui.View {
    private static final String ROW = "body ";
    private static final int BODIES = 6;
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
        Node purse = parts.purse(shown == null ? null : shown.coins());
        if (shown == null || shown.level() == null) return parts.page(purse, Where.instead(ui, door, shown == null, new Where("Levels aren't on yet", "")), null);
        if (ui.focus().startsWith(ROW)) pick = Integer.parseInt(ui.focus().substring(ROW.length()));
        int mine = Show.tier(shown.level()), chosen = pick < 0 ? mine : pick;
        Node[] rows = new Node[BODIES];
        for (int tier = 0; tier < rows.length; tier++) rows[tier] = row(ui, parts, tier, mine, tier == chosen);
        return parts.page(purse, parts.split(ui.roomy() ? 302 : 183, side(ui, parts, chosen, mine), Node.column(parts.list(chosen, rows).fill()).pad(0, 4)), Where.foot(ui, door));
    }

    private Node side(Ui ui, Parts parts, int tier, int mine) {
        int size = ui.roomy() ? 132 : 88, orbit = ui.roomy() ? 218 : 146, left = first(tier) - shown.level();
        String level = "Level " + (tier == mine ? shown.level() : first(tier));
        String more = tier == mine ? String.format(Locale.ROOT, "%,d XP to go", shown.left()) : tier < mine ? "Reached" : levels(left) + " to go";
        Node body = Node.stack(tier == mine ? parts.orbit(orbit, shown.share()) : null, parts.body(tier, size, orbit, 1)).center().size(orbit, orbit).yields();
        return Node.column(body, Node.text(level, Theme.WHITE).scale(ui.roomy() ? 3 : 2), Node.text(more, ui.theme().quiet)).center().gap(8).says(level, "Level", "", more);
    }

    private Node row(Ui ui, Parts parts, int tier, int mine, boolean on) {
        Theme t = ui.theme();
        String level = "Level " + first(tier), more = tier == mine ? "You" : tier < mine ? "Reached" : "in " + levels(first(tier) - shown.level());
        Node state = tier < mine ? Node.stack().size(Icon.TICK.wide, Icon.TICK.tall).paint(p -> p.mark(Icon.TICK, 0, 0, t.icon(Icon.TICK.hue))) : Node.text(more, tier != mine ? t.quiet : t.contrast ? Theme.WHITE : t.b);
        return Node.row(parts.body(tier, ui.roomy() ? 38 : 24, ui.roomy() ? 52 : 32, tier > mine ? .5f : 1), Node.text(level, on ? Theme.WHITE : tier > mine ? t.quiet : t.soft), Node.space(), state).gap(12).pad(ui.roomy() ? 15 : 9, 0).center().height(ui.roomy() ? 52 : 32).fill()
            .key(ROW + tier).says(level, "Level", more, "").act(() -> pick = tier);
    }

    private static int first(int tier) { return Math.max(1, tier * 10); }
    private static String levels(int count) { return count + (count == 1 ? " level" : " levels"); }
}
