package odyssey.lookup;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Supplier;
import odyssey.lookup.Catalogue.Kind;
import odyssey.map.WorldMap;
import odyssey.sidebar.Bookmarks;
import odyssey.ui.Edit;
import odyssey.ui.Icon;
import odyssey.ui.Key;
import odyssey.ui.Kit;
import odyssey.ui.Node;
import odyssey.ui.Paint;
import odyssey.ui.Parts;
import odyssey.ui.Theme;
import odyssey.ui.Thing;
import odyssey.ui.Turn;
import odyssey.ui.Ui;

public final class LookupView implements Ui.View {
    private record Shelf(String name, Thing sign, Set<Kind> kinds) {}
    private record Past(String query, int shelf, String title, int[] found, int chosen, int scroll) {}

    private static final String HINT = "Search, or try #walkspeed>15";
    private static final int CELL = 20, MOST = 1600;
    private static final List<Shelf> SHELVES = List.of(new Shelf("Everything", Thing.EVERYTHING, EnumSet.allOf(Kind.class)), new Shelf("Weapons", Thing.WEAPON, Set.of(Kind.WEAPON)), new Shelf("Armour", Thing.ARMOUR, Set.of(Kind.ARMOUR)),
        new Shelf("Accessories", Thing.RING, Set.of(Kind.ACCESSORY)), new Shelf("Ingredients", Thing.HERB, Set.of(Kind.INGREDIENT)), new Shelf("Materials and tools", Thing.TOOL, Set.of(Kind.MATERIAL, Kind.TOOL)), new Shelf("Recipes", Thing.SCROLL, Set.of(Kind.RECIPE)),
        new Shelf("Tomes and charms", Thing.BOOK, Set.of(Kind.TOME, Kind.CHARM)), new Shelf("Places", Thing.PIN, Set.of(Kind.PLACE, Kind.TERRITORY)), new Shelf("Events", Thing.EVENT, Set.of(Kind.EVENT)));
    private final Edit query = new Edit(48, text -> {
        Results.typed(text);
        search();
    });
    private final Results results = new Results();
    private final Deque<Past> trail = new ArrayDeque<>();
    private final Turn turn = new Turn();
    private final Supplier<Library.Snapshot> library;
    private final Bookmarks bookmarks;
    private Library.Snapshot data;
    private int[] found = new int[0];
    private boolean ready;
    private String title = "", trouble = "", meaning = "";
    private int shelf, chosen = -1, last, asked = -1, zoom = 1;
    private boolean uses;
    private Node grid;
    private Card card;
    private Ui ui;

    public LookupView(String start, Bookmarks bookmarks) {
        this(Library::snapshot, bookmarks);
        query.set(start);
    }

    private LookupView(Supplier<Library.Snapshot> library, Bookmarks bookmarks) {
        this.bookmarks = bookmarks;
        this.library = library;
        query.known(text -> results.known(data, text));
        data = library.get();
    }

    public static Ui.View rehearsal() {
        Library.Snapshot sample = Sample.snapshot();
        return new LookupView(() -> sample, new Bookmarks());
    }

    public LookupView(int id, boolean uses, Bookmarks bookmarks) {
        this(Library::snapshot, bookmarks);
        asked = id;
        this.uses = uses && data.relations().uses(id).length > 0;
    }

    @Override
    public String title() { return "Lookup"; }

    @Override
    public String typing() { return "query"; }

    @Override
    public boolean stale() { return changed() | (card != null && card.mapped() && WorldMap.get().tick(ui)); }

    private boolean changed() { return trail.isEmpty() && data != library.get() || !trouble.equals(Library.problem()); }

    private void read() {
        data = library.get();
        ready = true;
        search();
        if (asked < 0) return;
        found = uses ? data.relations().uses(asked) : new int[] {asked};
        title = data.catalogue().name(asked) + (uses ? ", uses" : "");
        chosen = 0;
        asked = -1;
    }

    private void search() {
        title = "";
        trail.clear();
        chosen = -1;
        last = 0;
        if (ui != null) ui.home();
        if (data.search() == null) return;
        found = results.of(data, query.text(), SHELVES.get(shelf).kinds);
        String typed = query.text().toLowerCase(Locale.ROOT);
        meaning = typed.isBlank() ? "" : String.join(", ", data.search().understood().stream().filter(label -> !typed.contains(label.toLowerCase(Locale.ROOT))).toList());
    }

    private void go(String way, int[] to, int from) {
        if (to.length == 0) return;
        trail.push(new Past(query.text(), shelf, title, found, chosen < 0 ? last : chosen, ui.scrolling()));
        title = data.catalogue().name(from) + ", " + way.toLowerCase(Locale.ROOT);
        found = to;
        chosen = -1;
        last = 0;
        ui.home();
    }

    @Override
    public boolean escape() {
        if (card != null && card.shut()) return true;
        if (!trail.isEmpty()) {
            Past back = trail.pop();
            query.set(back.query);
            shelf = back.shelf;
            title = back.title;
            found = back.found;
            chosen = back.chosen;
            ui.home();
            ui.jump(back.scroll);
        } else if (query.text().isEmpty()) return false;
        else {
            query.set("");
            Results.typed("");
            search();
        }
        return true;
    }

    @Override
    public boolean key(Key key) {
        if (key == Key.MENU && found.length > 0 && (ui.focus().equals("query") || ui.focus().equals("grid"))) {
            follow(found[current()]);
            return true;
        }
        boolean free = query.text().isEmpty();
        int step = switch (key) {
            case DOWN -> chosen < 0 ? 1 : grid.columns();
            case UP -> -grid.columns();
            case RIGHT -> free ? 1 : 0;
            case LEFT -> free ? -1 : 0;
            default -> 0;
        };
        if (step == 0 || found.length == 0 || ui.focus().equals("lines")) return false;
        chosen = ui.choice(chosen);
        chosen = chosen < 0 ? 0 : Math.clamp(chosen + step, 0, found.length - 1);
        ui.reveal(grid, chosen);
        return true;
    }

    @Override
    public Node build(Ui ui) {
        if (this.ui != ui) {
            card = new Card(ui, turn, bookmarks);
            ui.focusNext("query");
        }
        this.ui = ui;
        trouble = Library.problem();
        if (!ready && data.catalogue() != null || changed()) read();
        Parts parts = new Parts(ui);
        Theme theme = ui.theme();
        Catalogue all = data.catalogue();
        int over = ui.cell() < found.length ? ui.cell() : -1;
        if (over >= 0 && over != last) card.rest();
        if (over >= 0) last = over;
        int shown = current();
        String about = title.isEmpty() ? meaning : title, number = "%,d".formatted(found.length);
        zoom = 1;
        while ((ui.wide() - 280) / (CELL * zoom) * ((ui.high() - 90) / (CELL * zoom)) > MOST) zoom++;
        grid = Node.stack().key("grid").cells(CELL * zoom, found.length)
            .says("Results", "Grid", shown < 0 ? "nothing found" : all.name(found[shown]) + ", " + (shown + 1) + " of " + found.length, "")
            .act(() -> chosen = ui.cell() < 0 ? shown : ui.cell()).second(() -> {
                if (ui.cell() >= 0) follow(found[ui.cell()]);
            });
        grid.under(p -> cells(p, parts, all, over));
        String[] right = all == null ? new String[0] : about.isEmpty() ? new String[] {number} : new String[] {about + ", " + number, number};
        Node field = parts.field("query", all == null ? "" : HINT, Icon.SEARCH, 60, query, "", right).fill();
        Node head = Node.row(trail.isEmpty() ? null : parts.key(Icon.BACK, "Back", false, this::escape), field).gap(5).fill();
        String none = all != null ? "Nothing found" : trouble.isEmpty() ? "Loading" : "Wynncraft can't be reached";
        Node body = Node.row(Kit.pane(rail(parts).pad(3, 3))).gap(5);
        if (shown < 0) body.with(Node.column(Node.words(none, theme.bare)).pad(4, 7).grow(1));
        else body.with(Kit.pane(Node.column(grid).pad(4, 4).grow(1)), card.build(data, found[shown], (way, to) -> go(way, to, found[shown])));
        return parts.page(head, body, null);
    }

    private int current() { return ui.cell() >= 0 && ui.cell() < found.length ? ui.cell() : chosen >= 0 ? chosen : Math.min(last, found.length - 1); }

    private void follow(int id) {
        Relations links = data.relations();
        if (links.from(id).length > 0) go("From", links.from(id), id);
        else go("Uses", links.uses(id), id);
    }

    private Node rail(Parts parts) {
        Node[] rows = new Node[SHELVES.size()];
        for (int i = 0; i < rows.length; i++) {
            int at = i;
            rows[i] = parts.entry(SHELVES.get(i).sign, SHELVES.get(i).name, i == shelf, () -> {
                shelf = at;
                search();
            }).yields();
        }
        return parts.list(shelf, rows).gap(1).tall(Integer.MAX_VALUE);
    }

    private void cells(Paint p, Parts parts, Catalogue all, int over) {
        int[] rows = ui.rows(grid);
        int cell = CELL * zoom;
        for (int i = rows[0] * grid.columns(); i < Math.min(found.length, rows[1] * grid.columns()); i++) {
            int id = found[i], x = i % grid.columns() * cell, y = i / grid.columns() * cell;
            p.part(id);
            parts.slot(p, x, y, cell - 2, Card.tint(all, id), i == over, i == chosen);
            p.sprite(Card.picture(all, id), x + (cell - 16 * zoom) / 2 - 1, y + (cell - 16 * zoom) / 2 - 1, zoom, Theme.WHITE);
        }
    }
}
