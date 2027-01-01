package odyssey.level;

import java.time.ZonedDateTime;
import java.util.List;
import java.util.function.Consumer;
import odyssey.home.Door;
import odyssey.home.Where;
import odyssey.hud.Tracked;
import odyssey.net.Asks;
import odyssey.net.Lists;
import odyssey.net.Model;
import odyssey.ui.Icon;
import odyssey.ui.Node;
import odyssey.ui.Parts;
import odyssey.ui.Kit;
import odyssey.ui.Theme;
import odyssey.ui.Ui;

public final class QuestsView implements Ui.View {
    public interface Source {
        Lists.Events events();
        void read();
        void swap(String quest, Consumer<String> answer);
        boolean guest();
        ZonedDateTime time();
        void join(String event, Consumer<String> answer);
    }

    private static final String ROW = "quest ";
    private final Source source;
    private final Door door;
    private Door.Now now;
    private Lists.Events events;
    private long minute;
    private int place;
    private String pick = "", trouble = "";
    private Ui ui;
    private Parts parts;
    private Theme t;

    public QuestsView(Source source, Door door) {
        this.source = source;
        this.door = door;
    }

    @Override
    public String title() { return "Quests"; }

    @Override
    public boolean stale() { return now != door.now() || events != source.events() || minute != source.time().toEpochSecond() / 60; }

    @Override
    public Node build(Ui ui) {
        this.ui = ui;
        parts = new Parts(ui);
        t = ui.theme();
        if (now != door.now()) trouble = "";
        now = door.now();
        events = source.events();
        ZonedDateTime time = source.time();
        long before = minute;
        minute = time.toEpochSecond() / 60;
        if (before != 0 && before != minute) source.read();
        Model.Me me = now.data().me();
        List<Quests.Group> groups = Quests.groups(me, now.live() ? events : null, source.guest(), time);
        if (groups.isEmpty()) {
            boolean on = me != null && (me.quests() != null || me.cards() != null);
            return parts.page(null, Where.instead(ui, door, me == null, on ? new Where("No quests right now", "") : new Where("Quests aren't on yet", "")), null);
        }
        List<Quest> all = groups.stream().flatMap(group -> group.quests().stream()).toList();
        if (!pick.isEmpty() && all.stream().noneMatch(quest -> quest.id().equals(pick))) pick = all.get(Math.min(place, all.size() - 1)).id();
        for (int i = 0; i < all.size(); i++) if (all.get(i).id().equals(pick)) place = i;
        Node page = Node.column().gap(2).fill();
        for (Quests.Group group : groups) {
            Node[] facts = facts(Node.text(group.time(), t.bare), null, null, null, null);
            page.with(Node.row(Node.stack().width(ICON), Node.text(group.name(), t.b), Node.space()).with(facts).gap(GAP).pad(EDGE, 0).center().height(17).fill().key("group " + group.name()));
            page.with(Kit.pane(Node.column(group.quests().stream().map(this::open).toArray(Node[]::new)).fill()), Node.stack().height(3));
        }
        if (!trouble.isEmpty() && all.stream().noneMatch(quest -> quest.id().equals(pick) && more(quest) != null)) page.with(Node.row(Node.stack().width(ICON), Node.text(trouble, Theme.BAD)).gap(GAP).pad(EDGE, 0));
        return parts.page(null, page.scroll().rail(-9).grow(1), Where.foot(ui, door));
    }

    private static final int ICON = 24, GAP = 8, EDGE = 6;

    private Node[] facts(Node time, Node count, Node bar, Node pay, Node end) {
        boolean wide = ui.wide() >= 560;
        return new Node[] {wide ? Node.row(time).width(104) : null, Node.row(Node.space(), count).width(wide ? 74 : 62), Node.row(bar).center().width(wide ? 80 : 44), Node.row(Node.space(), pay).width(34), Node.row(Node.space(), end).center().width(9)};
    }

    private Node open(Quest quest) {
        Node more = more(quest);
        boolean on = quest.id().equals(pick) && more != null, over = quest.over(), wide = ui.wide() >= 560;
        Node state = over || quest.state() == Quest.State.JOINED ? Node.text(word(quest), t.icon(Icon.TICK.hue)) : quest.goal() > 0 ? Node.text(Quests.count(quest.done(), quest.goal()), t.soft) : quest.note().isEmpty() ? null : Node.text(quest.note(), t.soft);
        Node bar = quest.goal() > 0 ? Kit.thin(wide ? 80 : 44, over ? 1 : quest.share(), over) : quest.state() == Quest.State.JOIN ? parts.button("Join", null, Parts.Kind.MAIN, () -> source.join(quest.id(), this::told)).fill() : null;
        Node arrow = more == null ? null : Kit.arrow(on);
        Node name = Node.text(quest.told(), over ? t.quiet : Theme.WHITE);
        Node line = Node.row(parts.thing(quest.thing(), 2, over ? .55 : 1), wide || quest.side().isEmpty() ? name : Node.column(name, Node.text(quest.side(), t.quiet)).gap(4), Node.space())
            .with(facts(quest.side().isEmpty() ? null : Node.text(quest.side(), t.quiet), state, bar, quest.coins() > 0 ? Kit.edels(ui, quest.coins(), "+", over ? t.quiet : Theme.WHITE, over ? .75 : 1) : null, arrow)).gap(GAP).pad(EDGE, 0).center().height(28).fill();
        Node row = Node.column(line).fill().key(ROW + quest.id()).says(quest.told(), "Quest", over ? word(quest) : quest.goal() > 0 ? Quests.count(quest.done(), quest.goal()) : quest.side(), "");
        if (more != null) row.act(() -> {
            trouble = "";
            pick = on ? "" : quest.id();
        });
        if (on) row.with(more);
        return Kit.open(ui, row, on);
    }

    private Node more(Quest quest) {
        Node more = Node.column().gap(8).fill();
        if (!quest.other().isEmpty() && !quest.over()) more.with(Node.row(Node.stack().width(ICON), Node.text("or " + quest.other().substring(0, 1).toLowerCase(java.util.Locale.ROOT) + quest.other().substring(1), t.soft), Node.space())
            .with(facts(null, Node.text(Quests.count(quest.days(), quest.all()), t.soft), Kit.thin(ui.wide() >= 560 ? 80 : 44, quest.days() / (double) quest.all(), false), null, null)).gap(GAP).pad(EDGE, 0).center().fill());
        Node keys = Node.row(Node.stack().width(ICON)).gap(GAP).center().pad(EDGE, 0).height(19).fill();
        if (quest.state() == Quest.State.OPEN) {
            if (Tracked.all()) keys.with(parts.button("Hide all from HUD", null, Parts.Kind.PLAIN, () -> Tracked.all(false)));
            else keys.with(parts.button(Tracked.has(quest.id()) ? "Hide from HUD" : "Show on HUD", null, Parts.Kind.PLAIN, () -> Tracked.toggle(quest.id())),
                parts.button("Show all", null, Parts.Kind.PLAIN, () -> Tracked.all(true)));
            if (quest.swaps() && now.live()) keys.with(parts.button("Swap", null, Parts.Kind.PLAIN, () -> source.swap(quest.id(), this::told)));
        }
        if (quest.goal() > 0 && !quest.note().isEmpty()) keys.with(Node.text(quest.note(), t.quiet));
        if (!trouble.isEmpty() && quest.id().equals(pick)) keys.with(Node.text(trouble, Theme.BAD));
        return keys.kids().size() > 1 || !more.isEmpty() ? more.with(keys.kids().size() > 1 ? keys : null, Node.stack().height(0)).gap(6) : null;
    }

    private void told(String refusal) {
        trouble = refusal == null ? "" : Asks.reason(refusal);
        ui.invalidate();
    }

    private static String word(Quest quest) {
        return switch (quest.state()) {
            case EARNED -> "Earned";
            case JOINED -> "You're in";
            default -> "Done";
        };
    }
}
