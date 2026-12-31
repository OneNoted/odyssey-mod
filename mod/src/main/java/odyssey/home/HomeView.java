package odyssey.home;

import java.time.Clock;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import odyssey.home.People.One;
import odyssey.level.Show;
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
    private int version = -1;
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
        if (!now.known()) return parts.page(null, parts.split(side("me", door.player().name(), 0, Worn.NOTHING, door.player().uuid(), "", t.quiet, null), Where.of(now).block(ui, door).pad(10, 0)), null);
        Person other = person == null ? null : data.people().get(person);
        List<One> found = People.matching(everyone, find.text());
        long online = everyone.stream().filter(One::online).count();
        String count = !find.text().isBlank() ? found.size() + " found" : told() ? online + " online" : everyone.size() + (everyone.size() == 1 ? " person" : " people");
        return parts.page(parts.purse(data.me() == null ? null : data.me().coins()), parts.split(other == null ? me() : someone(other),
            parts.field("find", "Find someone", Icon.SEARCH, 0, find, "", count).fill(), people(found)), Where.foot(ui, door));
    }

    private boolean told() { return now.live() && (!data.access().guest() || People.told(data)); }

    private Node people(List<One> found) {
        if (found.isEmpty()) return Node.column(Node.text(everyone.isEmpty() ? "Nobody else yet" : "Nobody found", t.quiet));
        Node list = Node.column().gap(7);
        found.stream().collect(Collectors.groupingBy(this::place, LinkedHashMap::new, Collectors.toList())).forEach((place, here) -> {
            boolean near = here.getFirst().near();
            int open = here.stream().map(one -> one.person().id()).toList().indexOf(person);
            Node head = place.isEmpty() ? null : Node.row(Node.text(near ? place + ", with you" : place, near ? t.b : t.quiet), Node.space(), Node.text("" + here.size(), t.quiet)).pad(4, 0).fill();
            list.with(Node.column(head, parts.tiles(ui.roomy() ? 118 : 104, open, here.stream().map(this::row).toArray(Node[]::new)).fill()).gap(5).fill().key("place " + place));
        });
        return list;
    }

    private String place(One one) { return one.world() != null ? one.world() : !told() ? "" : one.online() ? "Online" : "Offline"; }

    private Node row(One one) {
        Person who = one.person();
        Worn worn = Worn.of(who.look());
        boolean open = who.id().equals(person);
        double light = one.online() || open || !told() ? 1 : .75;
        Node name = Node.stack().height(7).fill();
        return line(face(worn, one.account(), size(), light), name.paint(p -> worn.name(p, who.name(), 0, 0, name.width(), 1, open ? Theme.WHITE : Theme.TEXT, light)))
            .pad(4, 0).key("person " + who.id()).says(who.name(), "Person", place(one), "").act(() -> person = open ? null : who.id());
    }

    private int size() { return ui.roomy() ? 16 : 8; }
    private Node line(Node... parts) { return Node.row(parts).gap(6).center().height(ui.roomy() ? 22 : 16).fill(); }
    private Node face(Worn worn, String account, int size, double light) { return Node.stack().size(size, size).paint(p -> worn.head(p, faces, account, 0, 0, size, light)); }

    private Node me() {
        Person self = data.self();
        Model.Me me = data.me();
        List<Account> live = self == null ? List.of() : self.accounts(), mine = data.access().accounts() == null ? live : data.access().accounts().stream()
            .map(account -> live.stream().filter(one -> one.uuid().equals(account.uuid())).findFirst().orElse(account)).toList();
        String main = self != null && People.main(self) != null ? People.main(self) : mine.isEmpty() ? null : mine.getFirst().uuid();
        String until = data.access().guest() ? until(data.access().until()) : "";
        return side("me", self != null ? self.name() : mine.isEmpty() ? "" : mine.getFirst().name(), me == null ? null : me.level(), Worn.of(me != null ? me.look() : self == null ? Map.of() : self.look()),
            main, until.isEmpty() && self != null ? People.role(self) : until, until.isEmpty() ? tint(self) : t.quiet, ui.roomy() ? rows(mine) : heads(mine));
    }

    private Node someone(Person who) {
        return side(who.id(), who.name(), who.level(), Worn.of(who.look()), People.main(who), who.guest() ? "Guest" : People.role(who), who.guest() ? t.quiet : tint(who), rows(who.accounts()));
    }

    private Node side(String key, String name, Integer level, Worn worn, String account, String role, int tint, Node accounts) {
        boolean roomy = ui.roomy(), planet = level != null && level > 0;
        int most = roomy ? 3 : 2, size = roomy ? 148 : 80;
        String about = worn.title() == null ? role : role.isEmpty() ? worn.title().words() : role + ", " + worn.title().words();
        Node back = Node.stack().size(17, 17).key("back").says("Back", "Button", "", "").tip("Back").act(() -> person = null), title = Node.stack().height(7 * most).fill();
        back.paint(p -> p.mark(Icon.BACK, (17 - Icon.BACK.wide) / 2, (17 - Icon.BACK.tall) / 2, ui.within(back) ? Theme.WHITE : t.soft));
        return Node.column(Node.stack(planet ? parts.body(Show.tier(level), size, size + 16, 1).tall(size) : face(worn, account, roomy ? 128 : 64, 1), key.equals("me") ? null : Node.column(back).grow(1)).center().height(size + 8).yields().fill(),
            title.paint(p -> worn.middle(p, name, title.width(), 0, title.width(), most, ui.type())),
            Node.column(planet ? Node.text("Level " + level, t.soft) : null, about.isEmpty() ? null : Node.text(about, tint)).center().gap(5).fill(), accounts).center().gap(roomy ? 10 : 6).key("side " + key);
    }

    private Node heads(List<Account> accounts) {
        Node row = Node.row().gap(10).pad(0, 6);
        for (Account account : accounts.subList(0, Math.min(6, accounts.size()))) row.with(face(Worn.NOTHING, account.uuid(), 16, light(accounts, account))
            .key(account.uuid()).says(account.name(), "Account", world(account), "").tip(account.name() + (world(account).isEmpty() ? "" : ", " + world(account))));
        return row;
    }

    private Node rows(List<Account> accounts) {
        int most = ui.roomy() ? 4 : 3, shown = accounts.size() > most ? most - 1 : accounts.size();
        Node out = Node.column().pad(0, 6).fill();
        for (Account account : accounts.subList(0, shown)) {
            double light = light(accounts, account);
            out.with(line(face(Worn.NOTHING, account.uuid(), size(), light), Node.text(account.name(), light < 1 ? t.quiet : Theme.TEXT).fill(), Node.text(world(account), t.soft)));
        }
        return out.with(shown < accounts.size() ? line(Node.stack().width(size()), Node.text(accounts.size() - shown + " more accounts", t.quiet)) : null);
    }

    private String world(Account account) { return !told() ? "" : data.access().guest() ? People.here(account) ? "Online" : "" : account.world() == null ? "" : account.world(); }
    private double light(List<Account> all, Account one) { return world(one).isEmpty() && all.stream().anyMatch(account -> !world(account).isEmpty()) ? .5 : 1; }

    private int tint(Person who) {
        return who == null || who.role() == null || who.role().colors().isEmpty() ? t.quiet : Theme.readable(who.role().colors().getFirst() | 0xFF000000, t.panel);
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
