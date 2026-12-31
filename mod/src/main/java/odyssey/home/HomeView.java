package odyssey.home;

import java.time.Clock;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import odyssey.home.People.One;
import odyssey.level.Progress;
import odyssey.net.Model;
import odyssey.net.Model.Account;
import odyssey.net.Model.Person;
import odyssey.net.Model.Snapshot;
import odyssey.shop.Faces;
import odyssey.shop.Looks;
import odyssey.shop.Worn;
import odyssey.ui.Edit;
import odyssey.ui.Icon;
import odyssey.ui.Node;
import odyssey.ui.Parts;
import odyssey.ui.Kit;
import odyssey.ui.Theme;
import odyssey.ui.Ui;

public final class HomeView implements Ui.View {
    private final Faces faces;
    private final Clock clock;
    private final Door door;
    private final Edit find = new Edit(24, text -> top());
    private Door.Now now;
    private Snapshot data;
    private Looks looks;
    private int version = -1, jobs;
    private List<One> everyone = List.of();
    private String person;
    private Ui ui;
    private Parts parts;
    private Theme t;

    public HomeView(Faces faces, Clock clock, Door door) {
        this.door = door;
        this.faces = faces;
        this.clock = clock;
    }

    public static List<String> words(Snapshot data) {
        List<String> out = new ArrayList<>(List.of("Home", "Find someone"));
        Person self = data.self();
        if (self != null) out.addAll(List.of(self.name(), self.level() == null ? "" : "Level " + self.level(), People.role(self)));
        People.around(data).stream().limit(50).forEach(one -> out.add(one.person().name()));
        return out;
    }

    @Override
    public String title() { return "Home"; }

    @Override
    public String typing() { return "find"; }

    @Override
    public boolean stale() { return now != door.now() || looks != Looks.now() || version != faces.version(); }

    @Override
    public boolean escape() {
        if (person == null && find.text().isEmpty()) return false;
        if (person == null) {
            find.set("");
            top();
        }
        person = null;
        return true;
    }

    private void top() { if (ui != null) ui.home(); }

    @Override
    public Node build(Ui ui) {
        this.ui = ui;
        parts = new Parts(ui);
        t = ui.theme();
        now = door.now();
        looks = Looks.now();
        version = faces.version();
        faces.paint();
        if (data != now.data()) everyone = People.around(now.data());
        data = now.data();
        if (!now.known()) return parts.page(null, Node.row(Where.of(now).block(ui, door).grow(1), side("me", door.player().name(), 0, Worn.NOTHING, door.player().uuid(), "", t.quiet, null)).gap(10).grow(1), null);
        Person other = person == null ? null : data.people().get(person);
        List<One> found = People.matching(everyone, find.text());
        long online = everyone.stream().filter(One::online).count();
        String count = !find.text().isBlank() ? found.size() + " found" : told() ? online + " online" : everyone.size() + (everyone.size() == 1 ? " person" : " people");
        boolean wide = ui.wide() >= 560;
        jobs = Math.clamp(everyone.stream().mapToInt(one -> ui.type().width(one.person().guest() ? "Guest" : People.role(one.person()), false)).max().orElse(0), 40, 146);
        Node list = found.isEmpty() ? Node.column(Node.text(everyone.isEmpty() ? "Nobody else yet" : "Nobody found", t.bare)).fill() : worlds(found);
        Node field = parts.field("find", "Find someone", Icon.SEARCH, 0, find, ""), foot = Where.foot(ui, door);
        Node left = Node.column(Node.row(field.width(wide ? 190 : 150), Node.space(), Node.text(count, t.bare)).center().fill(), list.scroll().rail(-7).grow(1)).gap(8).grow(1);
        return parts.page(null, Node.row(left, other == null ? me() : someone(other)).gap(wide ? 16 : 10).grow(1), foot);
    }

    private boolean told() { return now.live() && (!data.access().guest() || People.told(data)); }

    private String place(One one) { return one.world() != null ? one.world() : !told() ? "" : one.online() ? "Online" : "Offline"; }

    private Node worlds(List<One> found) {
        Node out = Node.column().gap(4).fill(), card = null;
        String last = null;
        for (One one : found) {
            boolean first = !place(one).equals(last);
            if (first) out.with(card = Kit.framed(Node.column().pad(2, 2).fill(), one.near()));
            card.with(open(one, first));
            last = place(one);
        }
        return out;
    }

    private Node open(One one, boolean first) {
        Person who = one.person();
        Worn worn = Worn.of(who.look());
        boolean open = who.id().equals(person), wide = ui.wide() >= 560;
        double light = one.online() || open || !told() ? 1 : .6;
        String role = who.guest() ? "Guest" : People.role(who), level = who.level() == null ? "" : "Level " + who.level();
        Node name = Node.stack().height(7).fill(), job = Node.stack().height(7);
        name.paint(p -> worn.name(p, who.name(), 0, 0, name.width(), 1, Theme.WHITE, light < 1 ? .85 : 1));
        int color = who.guest() ? t.quiet : tint(who);
        job.paint(p -> p.text(role, 0, 0, job.width(), color));
        Node head = face(worn, one.account(), 16, light, who.guest() ? 0 : role(who));
        Node world = Node.row(Node.space(), Node.text(place(one), !first ? t.quiet : one.near() ? t.b : one.world() != null ? t.soft : t.quiet)).width(wide ? 46 : 40);
        Node row = wide ? Node.row(head, name, job.width(jobs), Node.text(level, t.quiet).width(46), world) : Node.row(head, Node.column(name, Node.row(level.isEmpty() ? null : Node.text(level, t.quiet), job.fill()).gap(6).fill()).gap(4).fill(), world);
        return Kit.open(ui, row.gap(9).pad(6, 0).center().height(wide ? 24 : 28).fill().key("person " + who.id()).says(who.name(), "Person", place(one), "").act(() -> person = open ? null : who.id()), open, false);
    }

    private Node side(String key, String name, Integer level, Worn worn, String account, String role, int color, Node accounts) {
        boolean wide = ui.wide() >= 560, climbing = level != null && level > 0, mine = key.equals("me");
        int across = wide ? 186 : 158, head = wide ? 48 : 32;
        Node view = Node.stack().size(head + 8, head + 8), title = Node.stack().height(14).fill();
        view.paint(p -> {
            Kit.nook(p, 0, 0, head + 8, color == t.quiet ? 0 : color);
            worn.head(p, faces, account, 4, 4, head, 1);
        });
        String about = worn.title() == null ? role : role.isEmpty() ? worn.title().words() : role + ", " + worn.title().words();
        Progress me = mine ? Progress.of(data.me()) : null;
        Node gained = me == null || me.level() == null ? null : Node.column(Kit.thin(0, me.share(), false), Node.text("%,d XP to go".formatted(me.left()), t.quiet)).center().gap(5).fill();
        Node[] facts = {about.isEmpty() ? null : Node.text(about, color), climbing ? Node.text("Level " + level, t.soft) : null};
        int room = across - (wide ? 24 : 16);
        Node hero = Node.column(view, title.paint(p -> worn.middle(p, name, title.width(), 0, title.width(), 2, ui.type())),
            ui.type().width(about + "Level 00", false) + 8 > room ? Node.column(facts).gap(5).center() : Node.row(facts).gap(8).center(), gained).center().gap(wide ? 8 : 6).pad(wide ? 12 : 8, wide ? 11 : 7).width(across);
        return Node.column(Kit.framed(hero), accounts == null ? null : Kit.framed(accounts)).gap(4).width(across).key("side " + key);
    }

    private int size() { return ui.roomy() ? 16 : 8; }
    private Node line(Node... parts) { return Node.row(parts).gap(6).center().height(ui.roomy() ? 22 : 16).fill(); }
    private static int role(Person who) { return who.role() == null || who.role().colors().isEmpty() ? 0 : who.role().colors().getFirst() | 0xFF000000; }

    private Node face(Worn worn, String account, int size, double light, int hue) {
        return Node.stack().size(size, size).paint(p -> {
            Kit.nook(p, -2, -2, size + 4, hue);
            worn.head(p, faces, account, 0, 0, size, light);
        });
    }

    private Node me() {
        Person self = data.self();
        Model.Me me = data.me();
        List<Account> live = self == null ? List.of() : self.accounts(), mine = data.access().accounts() == null ? live : data.access().accounts().stream()
            .map(account -> live.stream().filter(one -> one.uuid().equals(account.uuid())).findFirst().orElse(account)).toList();
        String main = self != null && People.main(self) != null ? People.main(self) : mine.isEmpty() ? null : mine.getFirst().uuid();
        String until = data.access().guest() ? until(data.access().until()) : "";
        return side("me", self != null ? self.name() : mine.isEmpty() ? "" : mine.getFirst().name(), me == null ? null : me.level(), Worn.of(me != null ? me.look() : self == null ? Map.of() : self.look()),
            main, until.isEmpty() && self != null ? People.role(self) : until, until.isEmpty() ? tint(self) : t.quiet, rows(mine));
    }

    private Node someone(Person who) {
        return side(who.id(), who.name(), who.level(), Worn.of(who.look()), People.main(who), who.guest() ? "Guest" : People.role(who), who.guest() ? t.quiet : tint(who), rows(who.accounts()));
    }

    private Node rows(List<Account> accounts) {
        int most = ui.roomy() ? 4 : 3, shown = accounts.size() > most ? most - 1 : accounts.size();
        if (accounts.isEmpty()) return null;
        Node out = Node.column().pad(ui.roomy() ? 8 : 6, 5).fill();
        for (Account account : accounts.subList(0, shown)) {
            double light = light(accounts, account);
            out.with(line(face(Worn.NOTHING, account.uuid(), size(), light, 0), Node.text(account.name(), light < 1 ? t.quiet : Theme.TEXT).fill(), Node.text(world(account), t.soft)));
        }
        return out.with(shown < accounts.size() ? line(Node.stack().width(size()), Node.text(accounts.size() - shown + " more accounts", t.quiet)) : null);
    }

    private String world(Account account) { return !told() ? "" : data.access().guest() ? People.here(account) ? "Online" : "" : account.world() == null ? "" : account.world(); }
    private double light(List<Account> all, Account one) { return world(one).isEmpty() && all.stream().anyMatch(account -> !world(account).isEmpty()) ? .5 : 1; }

    private int tint(Person who) {
        return who == null || who.role() == null || who.role().colors().isEmpty() ? t.quiet : Theme.readable(who.role().colors().getFirst() | 0xFF000000, t.picked);
    }

    private String until(String at) {
        if (at == null) return "Guest";
        try {
            ZonedDateTime end = Instant.parse(at).atZone(clock.getZone());
            boolean today = end.toLocalDate().equals(ZonedDateTime.now(clock).toLocalDate());
            return "Guest until " + end.format(DateTimeFormatter.ofPattern(today ? "HH:mm" : "d MMM", Locale.ENGLISH));
        } catch (DateTimeParseException unread) {
            return "Guest";
        }
    }
}
