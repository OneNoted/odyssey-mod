package odyssey.sidebar;

import static odyssey.ui.Color.alpha;
import static odyssey.ui.Color.mix;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import odyssey.lookup.Card;
import odyssey.lookup.Catalogue;
import odyssey.lookup.Catalogue.Kind;
import odyssey.lookup.Library;
import odyssey.lookup.Names;
import odyssey.lookup.Results;
import odyssey.settings.Settings;
import odyssey.ui.Edit;
import odyssey.ui.Icon;
import odyssey.ui.Key;
import odyssey.ui.Node;
import odyssey.ui.Paint;
import odyssey.ui.Parts;
import odyssey.ui.Theme;
import odyssey.ui.Ui;

public final class SidebarView implements Ui.View {
    private record Need(int id, int amount) {}

    private static final int CELL = Shelf.CELL, GAP = Shelf.GAP, EDGE = Shelf.EDGE, FIELD = Shelf.FIELD, PINS = 6, LINES = 6, SMALL = 46, FULL = 36 * 64, HANDLE = 7, OUT = 6 * CELL - GAP + 2 * EDGE;
    private static final List<String> EXAMPLES = List.of("bow lvl>90 -fire", "bow lvl>90", "lvl>90");
    private static final float TWICE = .35f;
    private Reckon sum;
    private Amount amount;
    private String words = "";
    private int recipe = -1, broad, least, most;
    private Size size;
    private boolean copied;
    private Box result;
    private final Edit query = new Edit(48, this::typed);
    private final Results results = new Results();
    private final Bookmarks pins;
    private Chest chest;
    private Library.Snapshot data;
    private Ui ui;
    private Shelf shelf;
    private Theme theme;
    private Node grid;
    private int[] found = {}, lit = {};
    private List<List<Need>> needs = List.of();
    private Box block = new Box(0, 0, 0, 0);
    private List<Box> places = List.of();
    private int arranged, row, chosen = -1, pin = -1, seen, round, dragged = -1, tipped = -1, tipX = -1, tipY;
    private double dragX, dragY;
    private boolean onLeft, asked, awake, follow, sliding, shown, out, light, counts;
    private List<String> past = List.of();
    private int back;
    private float clicked = -1;

    public SidebarView(Bookmarks pins) {
        this.pins = pins;
        query.known(this::known);
    }

    @Override
    public String title() { return "Items"; }

    @Override
    public String typing() { return "query"; }

    @Override
    public boolean stale() {
        return chest != null && (data != Library.snapshot() || seen != chest.version() || pins.arrived() || shown != Settings.SIDEBAR.get() || light != Settings.LIGHT.get() || arranged != arrangement() || !query.text().equals(Results.last()));
    }

    private static int arrangement() { return Settings.COLUMNS.get() * 1000 + Settings.ROWS.get() * 2 + (Settings.SIDE.get().equals("Left") ? 1 : 0); }

    public void enter(Chest chest) {
        this.chest = chest;
        awake = out = asked = follow = sliding = false;
        dragged = chosen = tipped = -1;
        shelf = null;
    }

    public void leave() {
        Results.keep();
        chest = null;
        tipped = -1;
    }

    public List<Box> places() { return places; }
    public boolean counts() { return counts || recipe >= 0; }
    public boolean lights() { return light && shown && sum == null && !words.isBlank() && (found.length > 0 || !Reckon.begun(words)); }

    public int under() {
        if (ui == null || data == null || data.catalogue() == null) return -1;
        return pointed() >= 0 ? found[pointed()] : pin;
    }

    public int tipped() { return tipped; }
    public int tipX() { return tipX; }
    public int tipY() { return tipY; }

    public boolean over() { return result != null && ui.pointerX() >= result.x() && ui.pointerX() < result.right() && ui.pointerY() >= result.y() && ui.pointerY() < result.bottom() || ui.over() && (ui.pointing("pin ") || shelf == null || !shelf.covered(ui.pointerX(), ui.pointerY())); }

    public int chosen() {
        String held = ui == null ? "" : ui.focus();
        if (held.isEmpty()) return -1;
        if (pointed() >= 0) return found[pointed()];
        for (int id : pins.ids(data.catalogue())) if (id >= 0 && shows("pin " + Bookmarks.key(data.catalogue(), id))) return id;
        return held.equals("grid") && found.length > 0 ? found[Math.clamp(chosen, 0, found.length - 1)] : -1;
    }

    private boolean shows(String key) { return ui.on(key) || ui.focus().equals(key) && pointed() < 0 && !ui.pointing("pin "); }

    public boolean press(boolean second) {
        boolean ours = over();
        if (ours || ui.typing() || !ui.focus().isEmpty()) ui.press(second);
        if (!ours) ui.release();
        return ours;
    }

    public void find() {
        asked = true;
        ui.focusNext("query");
        ui.invalidate();
    }

    public void pin(int id) {
        pins.toggle(data.catalogue(), id);
        ui.invalidate();
    }

    private void clear() {
        Results.keep();
        query.set("");
        typed("");
        ui.invalidate();
    }

    private void past(int way) {
        if (past.isEmpty()) {
            String now = query.text().strip();
            past = new ArrayList<>(Results.past());
            past.remove(now);
            past.addFirst(query.text());
            back = 0;
        }
        int to = Math.clamp(back + way, 0, past.size() - 1);
        if (to == back) return;
        List<String> kept = past;
        query.set(kept.get(to));
        typed(kept.get(to));
        past = kept;
        back = to;
    }

    private void typed(String text) {
        past = List.of();
        Results.typed(text);
        search();
    }

    private void search() {
        chosen = -1;
        row = 0;
        copied = false;
        words = query.text();
        sum = Reckon.of(words);
        amount = sum == null ? Amount.of(words) : null;
        if (amount != null) words = amount.words();
        recipe = -1;
        if (data == null || data.catalogue() == null) return;
        found = sum != null ? new int[0] : results.of(data, words, words.isBlank() ? Results.ITEMS : Results.ALL);
        for (int i = 0; i < found.length && amount != null && !words.isBlank() && recipe < 0; i++) if (makes(found[i])) recipe = found[i];
        if (lit.length != data.catalogue().size()) lit = new int[data.catalogue().size()];
        round++;
        for (int id : found) lit[data.names().same(id)] = round;
    }

    private boolean makes(int id) { return data.catalogue().kind(id) == Kind.RECIPE && !needs(id).isEmpty(); }

    private List<Edit.Span> known(String text) {
        Amount many = Reckon.of(text) == null ? Amount.of(text) : null;
        if (many == null) return results.known(data, text);
        List<Edit.Span> out = new ArrayList<>(List.of(new Edit.Span(0, many.end())));
        for (Edit.Span span : results.known(data, many.words())) out.add(new Edit.Span(span.from() + many.from(), span.to() + many.from()));
        return out;
    }

    private boolean matches(int slot) {
        int id = chest.item(slot);
        if (id != Names.UNKNOWN) return lit[id] == round;
        return chest.text(slot).toLowerCase(Locale.ROOT).contains(words.strip().toLowerCase(Locale.ROOT));
    }

    @Override
    public boolean key(Key key) {
        boolean typing = ui.typing(), items = ui.focus().equals("grid");
        if (items && chosen < 0 && found.length > 0) chosen = 0;
        if (chosen >= 0 && pointed() >= 0) chosen = pointed();
        chosen = Math.min(chosen, found.length - 1);
        if (key == Key.ENTER && ui.focus().startsWith("pin ") && chosen() >= 0) {
            chest.open(chosen(), false);
            return true;
        }
        if (key == Key.ESCAPE) {
            if (query.text().isEmpty() || !typing) ui.blur();
            else clear();
        } else if (key == Key.TAB || !typing && !items) return false;
        else if (typing && (key == Key.UP || key == Key.DOWN)) past(key == Key.UP ? 1 : -1);
        else if (key == Key.ENTER && typing && sum != null) {
            Results.keep();
            chest.copy(sum.copy());
            copied = true;
            ui.invalidate();
        } else if (key == Key.ENTER && found.length > 0) use(found[Math.max(0, chosen)], false);
        else if (shelf == null) return false;
        else if (key == Key.PAGE_UP || key == Key.PAGE_DOWN) {
            scroll(key == Key.PAGE_UP ? -shelf.page() : shelf.page());
            chosen = chosen < 0 ? -1 : Math.clamp(chosen, row * shelf.columns(), Math.min(found.length, row * shelf.columns() + shelf.free()) - 1);
            ui.park();
        } else if (chosen < 0 ? key != Key.DOWN : key != Key.DOWN && key != Key.UP && key != Key.LEFT && key != Key.RIGHT) return false;
        else {
            if (found.length == 0) return true;
            if (chosen < 0) chosen = 0;
            else if (shelf.cell(chosen, row) < 0) show();
            else if (key == Key.LEFT || key == Key.RIGHT) chosen = Math.clamp(chosen + (key == Key.LEFT ? -1 : 1), 0, found.length - 1);
            else down(key == Key.UP ? -1 : 1);
            follow = true;
            ui.park();
        }
        return true;
    }

    private void twice() {
        if (ui.now() - clicked < TWICE) Settings.LIGHT.set(!Settings.LIGHT.get());
        clicked = ui.now() - clicked < TWICE ? -1 : ui.now();
    }

    @Override
    public Node build(Ui ui) {
        this.ui = ui;
        theme = ui.theme();
        Node root = Node.stack().size(ui.wide(), ui.high()).key("sidebar");
        grid = null;
        result = null;
        tipped = -1;
        places = new ArrayList<>();
        pin = -1;
        if (!awake) {
            awake = true;
            shown = Settings.SIDEBAR.get();
            ui.invalidate();
            return root;
        }
        shown = Settings.SIDEBAR.get();
        light = Settings.LIGHT.get();
        arranged = arrangement();
        onLeft = Settings.SIDE.get().equals("Left");
        seen = chest.version();
        boolean fresh = data != Library.snapshot(), other = !query.text().equals(Results.last());
        data = Library.snapshot();
        if (other) {
            query.set(Results.last());
            past = List.of();
        }
        if (fresh || other) search();
        if (!shown || data.catalogue() == null) return root;
        if (lights()) root.paint(this::slots);
        items(root);
        bookmarks(root);
        return root;
    }

    private void slots(Paint p) {
        for (int i = 0; i < chest.slots(); i++) {
            if (chest.item(i) == Chest.EMPTY) continue;
            p.part(i);
            if (matches(i)) p.box(chest.x(i) - 1, chest.y(i) - 1, CELL, CELL).cut(1).ring(theme.a, theme.b);
            else p.box(chest.x(i), chest.y(i), 16, 16).fill(alpha(theme.ink, .76));
        }
    }

    private void items(Node root) {
        Box container = chest.container();
        int wide = ui.wide(), high = ui.high();
        shelf = Shelf.of(beside(container, wide, high), chest.taken(), Settings.COLUMNS.get(), Settings.ROWS.get(), onLeft);
        boolean folded = shelf == null;
        if (folded) {
            fold(root, wide, high);
            if (!out) return;
            shelf = Shelf.of(new Box(onLeft ? 0 : wide - OUT, 0, OUT, high), List.of(), Settings.COLUMNS.get(), Settings.ROWS.get(), onLeft);
            if (shelf == null) return;
        }
        int room = folded ? 0 : onLeft ? container.x() - this.shelf.field().x() - GAP : this.shelf.field().right() - container.right() - GAP;
        Box panel = recipe < 0 ? null : panel(folded ? new Box(onLeft ? 0 : wide - OUT, 0, OUT, high) : beside(container, wide, high), folded ? List.of() : chest.taken(), room);
        Shelf shelf = this.shelf;
        row = Math.clamp(row, 0, shelf.last(found.length));
        if (chosen >= 0 && follow) show();
        follow = false;
        Catalogue all = data.catalogue();
        int reach = (onLeft ? shelf.right() + EDGE : wide) - shelf.left() + 1, over = marked(), line = shelf.high(), filled = shelf.cell(Math.min(found.length, row * shelf.columns() + shelf.free()) - 1, row) + 1;
        Node cells = Node.stack().at(shelf.left() - 1, shelf.top() - 1).size(reach, line).key("grid").grid(CELL, shelf.columns(), filled)
            .says("Items", "Grid", over < 0 ? found.length + " found" : all.name(found[over]) + ", " + (over + 1) + " of " + found.length, "")
            .act(() -> open(false)).second(() -> open(true)).roll(way -> scroll(-way)).pull((x, y, dropped) -> slide(x, y, dropped));
        cells.under(p -> cells(p, cells, all, over));
        grid = cells;
        Box at = shelf.field();
        Node field = new Parts(ui).field("query", hint(at.w() - 27), Icon.SEARCH, at.w(), query, "").says("Search", "Text field", sum == null ? query.text() : query.text() + " is " + sum.lines().getFirst(), "").at(at.x(), at.y()).act(this::twice).second(this::clear);
        field.under(p -> {
            if (light) p.line(3, FIELD - 1, at.w() - 6, 1);
        });
        root.with(sum == null ? cells : null, field);
        if (!folded) {
            for (int start = 0; sum == null && start < shelf.rows();) {
                int end = start, clear = clear(start);
                while (end < shelf.rows() && clear(end) == clear) end++;
                if (clear < shelf.columns()) places.add(new Box(onLeft ? 0 : shelf.left() - 1 + clear * CELL, shelf.top() - 1 + start * CELL, (onLeft ? shelf.right() + EDGE : reach) - clear * CELL, (end - start) * CELL));
                start = end;
            }
            places.add(new Box(at.x() - 1, at.y() - 1, at.w() + 2, at.h() + 2));
        }
        if (sum != null) answer(root, at, room);
        else if (panel != null) new Portions(over >= 0 && makes(found[over]) ? found[over] : recipe, panel.w(), panel.h()).show(root, panel);
        else if (found.length == 0 && !Reckon.begun(words)) root.with(Node.text("Nothing found", theme.quiet).at(shelf.left(), shelf.top() + 5));
        if (over >= 0 && dragged < 0) tip(found[over], shelf.left() + shelf.cell(over, row) % shelf.columns() * CELL, shelf.top() + shelf.cell(over, row) / shelf.columns() * CELL);
    }

    private Box beside(Box container, int wide, int high) {
        int from = onLeft ? 0 : container.right(), to = onLeft ? container.x() : wide;
        for (Box one : chest.taken()) if (one.y() <= 0 && one.bottom() >= high) {
            if (onLeft && one.right() >= to) to = Math.clamp(one.x(), 0, to);
            if (!onLeft && one.x() <= from) from = Math.clamp(one.right(), from, wide);
        }
        return new Box(from, 0, to - from, high);
    }

    private void answer(Node root, Box field, int room) {
        List<String> lines = new ArrayList<>(sum.lines());
        int many = lines.size();
        if (ui.typing()) lines.add(copied ? "Copied" : "Enter copies it");
        int w = Math.max(field.w(), Math.min(room, lines.stream().mapToInt(line -> ui.type().width(line, false)).max().orElse(0) + 16)), pad = w < 80 ? 4 : 8;
        List<List<String>> parts = lines.stream().map(line -> wrap(line, w - 2 * pad)).toList();
        int h = parts.stream().mapToInt(List::size).sum() * 11 + 11;
        Box at = new Box(onLeft ? field.x() : field.right() - w, Math.max(0, field.y() - h - GAP), w, h);
        result = at;
        places.add(at);
        root.with(Node.stack().at(at.x(), at.y()).size(w, h).key("answer").paint(p -> {
            new Parts(ui).slate(p, w, h);
            int y = 7;
            for (int i = 0; i < parts.size(); i++) for (String part : parts.get(i)) {
                p.text(part, pad, y, w - 2 * pad, i == 0 ? Theme.WHITE : i < many ? theme.soft : theme.quiet);
                y += 11;
            }
        }));
    }

    private Box panel(Box area, List<Box> taken, int room) {
        Box field = shelf.field();
        Size wanted = new Size(round, field, room);
        if (!wanted.equals(size)) {
            size = wanted;
            broad = field.w();
            for (int id : found) if (makes(id)) broad = Math.max(broad, Math.min(room, broad(id)));
            least = new Portions(recipe, broad, Integer.MAX_VALUE).tall;
            most = least;
            for (int id : found) if (makes(id)) most = Math.max(most, new Portions(id, broad, Integer.MAX_VALUE).tall);
        }
        for (int h = most; h >= SMALL; h = h > least ? least : h - 11) {
            Box at = new Box(onLeft ? field.x() : field.right() - broad, field.y() - h - GAP, broad, h);
            List<Box> all = new ArrayList<>(taken);
            all.add(at);
            Shelf less = Shelf.of(area, all, Settings.COLUMNS.get(), Settings.ROWS.get(), onLeft);
            if (at.y() < 0 || taken.stream().anyMatch(at::meets) || less == null || !less.field().equals(field) || h > least && less.free() * 2 < shelf.free()) continue;
            shelf = less;
            return at;
        }
        return null;
    }

    private int broad(int id) {
        Catalogue all = data.catalogue();
        int most = ui.type().width(amount.count() + " × " + all.name(id), false);
        for (Need need : needs(id)) {
            long whole = (long) need.amount * amount.count();
            most = Math.max(most, CELL + 2 + Math.max(ui.type().width(all.name(need.id), false), ui.type().width(carried(Math.max(FULL, whole), whole), false)));
        }
        return most + 16;
    }

    private record Size(int round, Box field, int room) {}

    private final class Portions {
        private record Part(int id, int have, long all, List<String> total, List<String> name) {
            private int tall() { return 14 + 11 * (name.size() + total.size()); }
        }

        private final List<Part> parts = new ArrayList<>();
        private final List<String> title;
        private final int pad, more, tall;

        private Portions(int id, int w, int room) {
            Catalogue all = data.catalogue();
            List<Need> needs = needs(id);
            pad = w < 80 ? 4 : 8;
            title = wrap(amount.count() + " × " + all.name(id), w - 2 * pad);
            int h = 10 + title.size() * 11;
            for (int i = 0; i < needs.size() && i < LINES; i++) {
                Need need = needs.get(i);
                long whole = (long) need.amount * amount.count();
                int space = w - 2 * pad - CELL - 2;
                List<String> total = ui.type().width(carried(Math.max(FULL, whole), whole), false) <= space ? List.of() : wrap("of %,d".formatted(whole), space);
                Part part = new Part(need.id, chest.carried(data.names().same(need.id)), whole, total, wrap(all.name(need.id), space));
                if (h + part.tall() + (i + 1 < needs.size() ? 11 : 0) > room) break;
                parts.add(part);
                h += part.tall();
            }
            more = needs.size() - parts.size();
            tall = h + (more > 0 ? 11 : 0);
        }

        private void show(Node root, Box at) {
            result = at;
            places.add(at);
            root.with(Node.stack().at(at.x(), at.y()).size(at.w(), at.h()).key("portions").paint(p -> {
                new Parts(ui).slate(p, at.w(), at.h());
                int y = 7;
                for (String line : title) {
                    p.text(line, pad, y, at.w() - 2 * pad, theme.quiet);
                    y += 11;
                }
                for (Part part : parts) {
                    p.sprite(Card.picture(data.catalogue(), part.id), pad, y + 2, Theme.WHITE);
                    int x = pad + CELL + 2;
                    x += p.text("%,d".formatted(part.have), x, y + 2, at.w() - pad - x, part.have >= part.all ? theme.b : Theme.WHITE);
                    if (part.total.isEmpty()) p.text(" of %,d".formatted(part.all), x, y + 2, at.w() - pad - x, theme.quiet);
                    int under = y + 13;
                    for (List<String> lines : List.of(part.total, part.name)) for (String line : lines) {
                        p.text(line, pad + CELL + 2, under, at.w() - 2 * pad - CELL - 2, lines == part.name ? theme.soft : theme.quiet);
                        under += 11;
                    }
                    y += part.tall();
                }
                if (more > 0) p.text("and " + more + " more", pad, y, at.w() - 2 * pad, theme.quiet);
            }));
        }
    }

    private static String carried(long have, long all) { return "%,d of %,d ".formatted(have, all); }

    private List<String> wrap(String line, int room) {
        List<String> out = new ArrayList<>();
        for (String amount : line.split(" (?=\\d)|(?<=\\D) ")) for (String word : ui.type().width(amount, false) > room ? amount.split(" ") : new String[] {amount}) {
            String gap = " ";
            for (String piece : ui.type().width(word, false) > room ? word.split("(?<=,)") : new String[] {word}) {
                String longer = out.isEmpty() ? piece : out.getLast() + gap + piece;
                if (out.isEmpty() || ui.type().width(longer, false) > room) out.add(piece);
                else out.set(out.size() - 1, longer);
                gap = "";
            }
        }
        return out;
    }

    private String hint(int room) {
        for (String one : ui.typing() ? EXAMPLES : List.of("Search")) if (ui.type().width(one, false) <= room) return one;
        return "";
    }

    private int clear(int line) {
        int out = 0;
        while (out < shelf.columns() && shelf.order()[line * shelf.columns() + (onLeft ? shelf.columns() - 1 - out : out)] < 0) out++;
        return out;
    }

    private void tip(int id, int x, int y) {
        tipped = id;
        tipX = pointed() < 0 && !ui.pointing("pin ") ? x + CELL / 2 : -1;
        tipY = y + CELL / 2;
    }

    private void scroll(int lines) {
        if (shelf == null) return;
        row = Math.clamp(row + lines, 0, shelf.last(found.length));
        ui.invalidate();
    }

    private void slide(double x, double y, boolean dropped) {
        if (shelf == null) return;
        if (!sliding && x >= shelf.right()) sliding = true;
        if (sliding) row = (int) Math.round(Math.clamp((y - shelf.top()) / shelf.high(), 0, 1) * shelf.last(found.length));
        if (dropped) sliding = false;
        ui.invalidate();
    }

    private void show() {
        while (row > 0 && chosen < row * shelf.columns()) row--;
        while (row < shelf.last(found.length) && chosen >= row * shelf.columns() + shelf.free()) row++;
    }

    private int pointed() { return shelf == null || ui == null ? -1 : shelf.item(ui.cell(), row, found.length); }

    private int marked() {
        int over = pointed();
        if (over >= 0 || found.length == 0) return over;
        int held = ui.focus().equals("grid") ? Math.max(0, chosen) : ui.typing() ? chosen : -1;
        return held >= 0 && shelf.cell(held, row) >= 0 ? held : -1;
    }

    private void down(int way) {
        int cell = shelf.cell(chosen, row), next = cell;
        do next += way * shelf.columns(); while (next >= 0 && next < shelf.order().length && shelf.item(next, row, found.length) < 0);
        int item = shelf.item(next, row, found.length), before = row;
        if (item < 0) {
            row = Math.clamp(row + way, 0, shelf.last(found.length));
            item = shelf.item(cell, row, found.length);
        }
        if (item >= 0 && (item != chosen || row != before)) chosen = item;
        else chosen = way > 0 ? found.length - 1 : -1;
    }

    private void fold(Node root, int wide, int high) {
        int edge = mix(theme.ink, theme.trimLit, .6), h = high - 2;
        if (ui.on("handle") || asked) out = true;
        else if (out && !ui.on("panel") && !ui.on("grid") && !ui.on("query") && !ui.typing() && ui.focus().isEmpty()) out = false;
        asked = false;
        places.add(out ? new Box(onLeft ? 0 : wide - OUT, 0, OUT, high) : new Box(onLeft ? 0 : wide - HANDLE, high / 2 - 20, HANDLE, 40));
        if (out) root.with(Node.stack().at(onLeft ? 0 : wide - OUT, 1).size(OUT, h).key("panel").says("Items", "Panel", "", "").paint(p -> p.box(onLeft ? -4 : 0, 0, OUT + 4, h).cut(3).fill(theme.panel, theme.deep).ring(edge)));
        else root.with(Node.stack().at(onLeft ? 0 : wide - HANDLE, high / 2 - 20).size(HANDLE, 40).key("handle").says("Items", "Button", "", "Slides out").act(() -> {}).paint(p -> {
            p.box(onLeft ? -3 : 0, 0, HANDLE + 3, 40).cut(3).fill(theme.panel, theme.deep).ring(edge);
            p.box(3, 14, 1, 12).fill(theme.quiet);
        }));
    }

    private void open(boolean uses) {
        if (pointed() >= 0) use(found[pointed()], uses);
    }

    private void use(int id, boolean uses) {
        Results.keep();
        chest.open(id, uses);
    }

    private void cells(Paint p, Node grid, Catalogue all, int over) {
        int plate = alpha(theme.ink, .42), columns = shelf.columns();
        for (int cell = 0; cell < shelf.order().length; cell++) if (shelf.item(cell, row, found.length) >= 0) p.box(cell % columns * CELL + 1, cell / columns * CELL + 1, 16, 16).fill(plate);
        int hot = over < 0 ? -1 : shelf.cell(over, row);
        if (hot >= 0) {
            int tint = Card.tint(all, found[over]);
            p.box(hot % columns * CELL, hot / columns * CELL, CELL, CELL).cut(1).fill(theme.lit, mix(theme.lit, tint, .2)).ring(mix(theme.trimLit, tint, .5));
            if (ui.focused(grid)) p.focus(hot % columns * CELL + 3, hot / columns * CELL + 3, CELL - 6, CELL - 6);
        }
        for (int cell = 0; cell < shelf.order().length; cell++) {
            int item = shelf.item(cell, row, found.length);
            if (item >= 0) p.sprite(Card.picture(all, found[item]), cell % columns * CELL + 1, cell / columns * CELL + 1, Theme.WHITE);
        }
        int last = shelf.last(found.length), high = shelf.high(), thumb = Math.max(12, high * shelf.rows() / (shelf.rows() + Math.max(1, last)));
        if (last > 0) p.box(grid.width() - 4, (high - thumb) * row / last, 3, thumb).cut(1).fill(sliding ? theme.b : theme.trimLit);
    }

    private List<Need> needs(int id) {
        Catalogue all = data.catalogue();
        int[] parts = Arrays.stream(data.relations().from(id)).filter(part -> all.kind(part) == Kind.MATERIAL).toArray();
        List<String> amounts = all.details(id).needs().stream().filter(need -> need.matches("\\d{1,6} × .*")).toList();
        List<Need> out = new ArrayList<>();
        for (int i = 0; i < amounts.size() && amounts.size() == parts.length; i++) out.add(new Need(parts[i], Integer.parseInt(amounts.get(i).split(" ", 2)[0])));
        return out;
    }

    private int across(List<Need> needs) {
        int wide = CELL;
        for (Need need : needs) wide += CELL + ui.type().width(count(need), false) + 5;
        return wide;
    }

    private String count(Need need) { return chest.carried(data.names().same(need.id)) + "/" + need.amount; }

    private void bookmarks(Node root) {
        Catalogue all = data.catalogue();
        int[] ids = Arrays.stream(pins.ids(all)).filter(id -> id >= 0).toArray();
        needs = Arrays.stream(ids).mapToObj(this::needs).toList();
        counts = needs.stream().anyMatch(one -> !one.isEmpty());
        Box container = chest.container(), side = Box.largest(new Box(onLeft ? container.right() + EDGE - 1 : EDGE - 1, container.y() - 1, (onLeft ? ui.wide() - container.right() : container.x()) - 2 * EDGE + 2, ui.high() - container.y() - EDGE), chest.taken(), CELL, CELL);
        if (side == null || ids.length == 0) return;
        boolean[] rich = new boolean[ids.length];
        int most = Math.min(side.w() / CELL, PINS), plain = 0, wide = 0;
        for (int i = 0; i < ids.length; i++) {
            int one = across(needs.get(i));
            rich[i] = one > CELL && one <= side.w();
            if (rich[i]) wide = Math.max(wide, one);
            else plain++;
        }
        int across = Math.max(1, Math.min(side.w() / CELL, Math.max(Math.min(most, plain), (wide + CELL - 1) / CELL)));
        int[] cells = Flow.cells(rich, across);
        block = new Box(onLeft ? side.x() : side.right() - Math.max(wide, Math.min(across, Math.max(1, plain)) * CELL), side.y(), across * CELL, side.h());
        Node top = null;
        for (int i = 0; i < ids.length; i++) {
            int at = i, id = ids[i], row = cells[i] / across;
            if ((row + 1) * CELL > block.h()) break;
            boolean held = i == dragged;
            int x = held ? (int) Math.round(dragX) - CELL / 2 : block.x() + cells[i] % across * CELL, y = held ? (int) Math.round(dragY) - CELL / 2 : block.y() + row * CELL;
            int broad = rich[i] ? across(needs.get(i)) : CELL;
            places.add(new Box(block.x() + cells[i] % across * CELL, block.y() + row * CELL, broad, CELL));
            Node node = Node.stack().at(Math.max(0, x), Math.max(0, y)).size(broad, CELL).key("pin " + Bookmarks.key(all, id)).says(all.name(id), "Bookmark", "", "")
                .act(() -> chest.open(id, false)).second(() -> chest.open(id, true)).pull((px, py, dropped) -> drag(at, cells, rich, across, px, py, dropped));
            String key = "pin " + Bookmarks.key(all, id);
            boolean hot = shows(key);
            node.paint(p -> bookmark(p, node, all, id, needs.get(at), rich[at], held, hot));
            if (hot) pin = id;
            if (held) top = node;
            else root.with(node);
            if (hot && dragged < 0) tip(id, x, y);
        }
        root.with(top);
    }

    private void drag(int at, int[] cells, boolean[] rich, int across, double x, double y, boolean dropped) {
        if (dragged < 0) dragged = at;
        dragX = x;
        dragY = y;
        int to = Flow.nearest(cells, rich, across, (x - block.x()) / CELL, (y - block.y()) / CELL);
        if (to >= 0 && to != dragged && dragged == at) {
            pins.move(at, to);
            dragged = to;
        }
        if (!dropped) return;
        dragged = -1;
        pins.changed();
    }

    private void bookmark(Paint p, Node node, Catalogue all, int id, List<Need> needs, boolean rich, boolean held, boolean hot) {
        if (hot || held) p.box(0, 0, node.width(), CELL).cut(1).fill(theme.lit).ring(theme.trimLit);
        else p.box(1, 1, node.width() - 2, 16).fill(alpha(theme.ink, .42));
        if (ui.focused(node)) p.focus(0, 0, node.width(), CELL);
        p.sprite(Card.picture(all, id), 1, 1, Theme.WHITE);
        int x = CELL;
        for (Need need : needs) {
            if (!rich) return;
            boolean enough = chest.carried(data.names().same(need.id)) >= need.amount;
            p.sprite(Card.picture(all, need.id), x + 1, 1, Theme.WHITE);
            x += CELL + p.text(count(need), x + CELL, 5, 60, enough ? theme.b : theme.quiet) + 5;
        }
    }
}
