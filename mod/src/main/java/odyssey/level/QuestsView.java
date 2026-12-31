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
        Node purse = parts.purse(me == null ? null : me.coins());
        if (groups.isEmpty()) {
            boolean on = me != null && (me.quests() != null || me.cards() != null);
            return parts.page(purse, Where.instead(ui, door, me == null, on ? new Where("No quests right now", "") : new Where("Quests aren't on yet", "")), null);
        }
        if (ui.focus().startsWith(ROW)) choose(ui.focus().substring(ROW.length()));
        List<Quest> all = groups.stream().flatMap(group -> group.quests().stream()).toList();
        Quest shown = all.stream().filter(quest -> quest.id().equals(pick)).findFirst().orElse(all.get(Math.min(place, all.size() - 1)));
        place = all.indexOf(shown);
        pick = shown.id();
        Node list = Node.column().gap(7);
        for (Quests.Group group : groups) {
            Node[] rows = group.quests().stream().map(quest -> row(quest, quest == shown)).toArray(Node[]::new);
            list.with(Node.column(Node.row(Node.text(group.name(), t.soft), Node.space(), Node.text(group.time(), t.quiet)).pad(4, 0).fill(), parts.list(group.quests().indexOf(shown), rows).fill()).gap(5).fill());
        }
        return parts.page(purse, parts.split(side(shown), list), Where.foot(ui, door));
    }

    private void choose(String quest) {
        if (!quest.equals(pick)) trouble = "";
        pick = quest;
    }

    private Node row(Quest quest, boolean on) {
        String state = quest.over() ? "" : quest.goal() > 0 ? Quests.count(quest.done(), quest.goal()) : quest.side();
        Node words = Node.column(Node.row(Node.text(quest.told(), on ? Theme.WHITE : quest.over() ? t.quiet : t.soft), Node.space(), Node.text(state, t.quiet)).gap(6).fill()).gap(3).fill();
        if (quest.goal() > 0 && !quest.over()) words.with(parts.meter(3, quest.share(), false));
        Node tick = quest.over() ? Node.stack().size(Icon.TICK.wide, Icon.TICK.tall).paint(p -> p.mark(Icon.TICK, 0, 0, t.icon(Icon.TICK.hue))) : null;
        return Node.row(parts.thing(quest.thing(), ui.roomy() ? 2 : 1, quest.over() ? .55 : 1), words, tick, Node.row(Node.space(), coins(quest, quest.over() && !on)).width(26)).gap(8).pad(6, 0).center().height(ui.roomy() ? 31 : 23).fill()
            .key(ROW + quest.id()).says(quest.told(), "Quest", quest.over() ? word(quest) : state, quest.note()).act(() -> choose(quest.id()));
    }

    private Node side(Quest quest) {
        boolean roomy = ui.roomy();
        Node side = Node.column(parts.thing(quest.thing(), roomy ? 12 : 6, quest.over() ? .55 : 1).yields(), Node.words(quest.told(), Theme.WHITE).center()).center().gap(8).key("side");
        if (quest.goal() > 0) side.with(Node.text(Quests.count(quest.done(), quest.goal()), Theme.WHITE).scale(roomy ? 3 : 2), parts.meter(roomy ? 7 : 5, quest.over() ? 1 : quest.share(), quest.over()));
        Node more = Node.column().center().gap(4).fill();
        if (quest.other().isEmpty()) for (String line : new String[] {quest.side(), quest.note()}) more.with(line.isEmpty() ? null : Node.words(line, t.quiet).center());
        else more.with(Node.row(Node.text("or " + quest.all() + " days", t.quiet), parts.meter(3, (double) quest.days() / quest.all(), false), Node.text(Quests.count(quest.days(), quest.all()), t.quiet)).gap(6).center().fill());
        return side.with(more.isEmpty() ? null : more, Node.space(), Node.column(trouble.isEmpty() ? coins(quest, quest.over()) : Node.words(trouble, Theme.BAD).center(), Node.row(buttons(quest)).gap(4).center().height(19).fill()).center().gap(6).fill());
    }

    private Node[] buttons(Quest quest) {
        if (quest.over() || quest.state() == Quest.State.JOINED) return new Node[] {Node.space(), Node.text(word(quest), t.soft), Node.space()};
        if (quest.state() == Quest.State.JOIN) return new Node[] {parts.button("Join", null, Parts.Kind.MAIN, () -> source.join(quest.id(), this::told)).fill()};
        if (quest.state() == Quest.State.COUNTS) return new Node[0];
        boolean kept = Tracked.id().equals(quest.id());
        return new Node[] {parts.button(kept ? "Hide from HUD" : "Show on HUD", null, Parts.Kind.PLAIN, () -> Tracked.keep(kept ? null : quest.id())).fill(),
            quest.swaps() && now.live() ? parts.button("Swap", null, Parts.Kind.PLAIN, () -> source.swap(quest.id(), this::told)) : null};
    }

    private void told(String refusal) {
        trouble = refusal == null ? "" : Asks.reason(refusal);
        ui.invalidate();
    }

    private Node coins(Quest quest, boolean quiet) { return quest.coins() > 0 ? parts.shards(quest.coins(), quiet) : null; }

    private static String word(Quest quest) {
        return switch (quest.state()) {
            case EARNED -> "Earned";
            case JOINED -> "You're in";
            default -> "Done";
        };
    }
}
