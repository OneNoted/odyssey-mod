package odyssey.map;

import static odyssey.ui.Color.alpha;
import static odyssey.ui.Color.mix;

import java.util.ArrayList;
import java.util.List;
import odyssey.lookup.Catalogue;
import odyssey.lookup.Catalogue.Kind;
import odyssey.lookup.Catalogue.Source;
import odyssey.lookup.Library;
import odyssey.map.World.Land;
import odyssey.map.World.Layer;
import odyssey.map.World.Spot;
import odyssey.settings.Settings;
import odyssey.ui.Edit;
import odyssey.ui.Host;
import odyssey.ui.Icon;
import odyssey.ui.Key;
import odyssey.ui.Node;
import odyssey.ui.Paint;
import odyssey.ui.Parts;
import odyssey.ui.Theme;
import odyssey.ui.Thing;
import odyssey.ui.Type;
import odyssey.ui.Ui;

public final class MapView implements Ui.View {
    private record Point(int x, int z) {}

    static final int EDGE = 8, TOP = 5, FIELD = 160, CARD = 176, ROWS = 6, STEP = 60, ROOM = 8;
    private static final float TWICE = .3f;
    private static boolean prepared;
    private final WorldMap map;
    private final Edit query = new Edit(48, text -> search());
    private final List<Integer> found = new ArrayList<>();
    private Library.Snapshot data = Library.snapshot();
    private int[] room = new int[0];
    private int picked;
    private boolean open;
    private long counted;
    private World numbered;
    private final int[] counts = new int[Layer.values().length + 1];
    private float clicked = -1;
    private double lastX = -1, lastY = -1, lastFar, lastAtX, lastAtZ;
    private Node area;
    private Ui ui;

    public MapView() { this(WorldMap.get()); }

    private MapView(WorldMap map) { this.map = map; }

    public static void prepare() {
        if (prepared) return;
        prepared = true;
        Worker.run(() -> {
            Ui ui = new Ui(new Rehearsal(), new Theme(Theme.WHITE, Theme.WHITE, false));
            Library.Snapshot nothing = new Library.Snapshot(null, null, null, null, 0);
            ui.open(new MapView(new WorldMap(() -> nothing)), 0);
            for (int i = 0; i < 3; i++) {
                ui.point(900 + i, 500);
                ui.frame(i / 60f, 1920, 1080, 4, false, false);
            }
        });
    }

    private static final class Rehearsal implements Host, Type {
        @Override
        public Type type() { return this; }
        @Override
        public String clipboard() { return ""; }
        @Override
        public void clipboard(String text) {}
        @Override
        public void close() {}
        @Override
        public int width(String text, boolean bold) { return text.length() * 6; }
        @Override
        public boolean shape(String text, boolean bold, Glyphs out) {
            out.glyph(0, 0, 5, 8, 0, 0, 5, 8, 0, false);
            return true;
        }
    }

    @Override
    public String title() { return "Map"; }

    @Override
    public String typing() { return "query"; }

    @Override
    public boolean stale() {
        if (ui == null) return true;
        if (ui.plain()) return false;
        map.point(pointed());
        boolean changed = map.tick(ui) | recount();
        if (map == WorldMap.known() && map.lands() && Claims.known() != null) WorldMap.owned(Claims.known().look(System.nanoTime()));
        if (!query.text().isBlank() && data.version() != Library.snapshot().version()) {
            search();
            changed = true;
        }
        double x = ui.pointerX(), y = ui.pointerY(), atX = map.view.x(), atZ = map.view.z(), far = map.view.far();
        if (x == lastX && y == lastY && atX == lastAtX && atZ == lastAtZ && far == lastFar) return changed;
        lastX = x;
        lastY = y;
        lastAtX = atX;
        lastAtZ = atZ;
        lastFar = far;
        changed |= map.hover(area != null && ui.hovered(area) ? map.under(x - area.left(), y - area.top()) : null);
        return changed;
    }

    private void search() {
        found.clear();
        picked = -1;
        data = Library.snapshot();
        if (data.search() == null || query.text().isBlank()) return;
        if (room.length < data.catalogue().size()) room = new int[data.catalogue().size()];
        int hits = data.search().run(query.text(), room);
        for (int i = 0; i < hits; i++) if (spot(data.catalogue(), room[i]) != null) found.add(room[i]);
    }

    private int fitting() { return Math.min(found.size(), ROWS + Math.max(0, ui.pageHigh() - 248) / 16); }

    private static Spot spot(Catalogue all, int id) {
        Kind kind = all.kind(id);
        Layer layer = kind == Kind.TERRITORY ? Layer.QUESTS : Layer.of(kind, all.sub(id));
        if (layer == null) return null;
        for (Source at : all.details(id).sources()) if (at.placed()) return new Spot(id, all.name(id), kind == Kind.TERRITORY ? "Territory" : all.sub(id), layer, at.x(), at.y(), at.z());
        return null;
    }

    private void go(int id) {
        Spot to = spot(data.catalogue(), id);
        Object land = null;
        for (Land one : map.world().lands) if (to.sub().equals("Territory") && one.name().equals(to.name())) land = one;
        map.choose(land == null ? to : land);
        map.view.fly(to.x(), to.z(), land == null ? -.625 : -1.125, ui.now());
        query.set("");
        found.clear();
    }

    @Override
    public boolean escape() {
        if (!query.text().isEmpty()) {
            query.set("");
            found.clear();
        } else if (map.chosen() != null) map.choose(null);
        else return false;
        return true;
    }

    @Override
    public boolean key(Key key) {
        boolean free = query.text().isEmpty();
        float now = ui.now();
        switch (key) {
            case UP, DOWN -> {
                if (ui.focus().startsWith("layer ")) return false;
                if (free) map.view.pan(0, key == Key.UP ? -STEP : STEP, now);
                else if (ui.focus().startsWith("result ")) return false;
                else {
                    picked = Math.clamp(picked() + (key == Key.UP ? -1 : 1), 0, Math.max(0, fitting() - 1));
                    ui.park();
                }
            }
            case LEFT, RIGHT -> {
                if (!free) return false;
                map.view.pan(key == Key.LEFT ? -STEP : STEP, 0, now);
            }
            case PAGE_UP, PAGE_DOWN -> map.view.zoom(key == Key.PAGE_UP ? 1 : -1, now);
            case HOME -> {
                if (!free) return false;
                map.view.fly((map.world().minX + map.world().maxX) / 2.0, (map.world().minZ + map.world().maxZ) / 2.0, -9, now);
            }
            case ENTER -> {
                if (free || found.isEmpty()) return !free;
                go(found.get(picked()));
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private int picked() {
        String held = ui.focus();
        boolean row = held.startsWith("result ");
        if (row || picked >= 0) for (int i = 0; i < fitting(); i++) if (ui.on("result " + i)) return i;
        return Math.min(fitting() - 1, row ? Integer.parseInt(held.substring(7)) : Math.max(0, picked));
    }

    private void click() {
        double x = ui.pointerX() - area.left(), y = ui.pointerY() - area.top();
        float now = ui.now();
        if (now - clicked < TWICE) {
            clicked = -1;
            map.view.zoom(1, x, y, now);
            return;
        }
        clicked = now;
        Object under = map.under(x, y);
        if (under instanceof Layout.Mark mark && mark.spots().size() > ROOM && map.view.far() < View.CLOSEST - .1) map.closer(under, now);
        else map.choose(under == null ? new Point((int) Math.floor(map.view.worldX(x)), (int) Math.floor(map.view.worldZ(y))) : under);
        if (map.chosen() != null) ui.focusNext("button Close");
    }

    private void shut() {
        map.choose(null);
        ui.focusNext("query");
    }

    @Override
    public Node build(Ui ui) {
        if (this.ui == null) {
            map.guide(List.of());
            map.arrive();
            if (map == WorldMap.known()) recall();
            if (Claims.known() != null) Claims.known().opened();
            ui.focusNext("query");
        }
        this.ui = ui;
        Parts parts = new Parts(ui);
        Theme t = ui.theme();
        int across = ui.pageWide(), down = ui.pageHigh();
        area = Node.stack().at(1, 2).size(across - 2, down - 3).key("map").says("World map", "Map", "", "Drag to move, scroll to zoom").grip(map.view).act(this::click);
        List<Node> plates = new ArrayList<>();
        area.paint(p -> {
            map.paint(p, 0, 0, across - 2, down - 3, 5);
            for (int i = 0; i < plates.size(); i++) map.cover(i, plates.get(i).left(), plates.get(i).top(), plates.get(i).width(), plates.get(i).height());
        });
        if (ui.plain()) return parts.window(across, down, area, parts.tabs().at(EDGE + 2, TOP + 2));
        Node tabs = parts.tabs();
        int room = across - 2 * EDGE - Parts.span(tabs) - 8, lower = room < ui.type().width("Search", false) + 48 ? 25 : 0, wide = lower > 0 ? FIELD : Math.min(FIELD, room), list = Math.max(wide, FIELD), beside = open ? list + 4 : 0;
        Node window = parts.window(across, down, area, plate(t, tabs, 2).at(EDGE, TOP), panel(parts, t, wide).at(across - EDGE - wide, TOP + 1 + lower));
        if (list > wide && (open || !found.isEmpty())) {
            Node below = rows(t, list);
            window.with(below.paint(p -> plate(p, t, list, below.height())).at(across - EDGE - list, TOP + 26));
        }
        Node aim = WorldMap.player() == null ? null : parts.key(Icon.AIM, "Where I am", false, () -> map.view.fly(WorldMap.player().x(), WorldMap.player().z(), -.375, ui.now()));
        Node tower = parts.tower(parts.key(Icon.PLUS, "Closer", false, () -> map.view.zoom(1, ui.now())), parts.key(Icon.MINUS, "Further away", false, () -> map.view.zoom(-1, ui.now())), aim);
        window.with(tower.at(EDGE, down - TOP - 2 - (aim == null ? 41 : 61)));
        if (map.chosen() != null && found.isEmpty()) window.with((map.chosen() instanceof Layout.Mark mark ? group(parts, t, mark) : card(parts, t)).at(across - EDGE - CARD - beside, 32 + lower));
        else if (map.hovered() instanceof Spot spot) window.with(names(t, List.of(spot)));
        else if (map.hovered() instanceof Layout.Mark mark) window.with(names(t, mark.spots()));
        if (map.lands() && map.hovered() instanceof Land land && map.owners().owner(land.name()) != null) window.with(owner(land, t));
        for (Node kid : window.kids()) if (kid != area) plates.add(kid);
        return window;
    }

    private static void plate(Paint p, Theme t, int w, int h) { p.box(0, 0, w, h).cut(4).fill(mix(t.panel, t.ink, .4)).ring(alpha(t.trim, .9)); }

    private static Node plate(Theme t, Node inside, int pad) {
        Node out = Node.stack(inside).pad(pad, pad);
        return out.paint(p -> plate(p, t, out.width(), out.height()));
    }

    private Node panel(Parts parts, Theme t, int w) {
        Node panel = Node.column().width(w);
        Runnable turn = () -> {
            open = !open;
            numbered = null;
            keep();
        };
        int word = ui.type().width("Layers", false) + 11;
        boolean room = w - word - 4 >= 84;
        int field = w - (room ? word : 17) - 4;
        panel.with(Node.row(parts.field("query", "Search", Icon.SEARCH, field, query, ""), room ? layers(t, word, turn) : parts.bar(parts.key(Icon.LINES, "Layers", open, turn).key("layers"))).pad(2, 1));
        if (w >= FIELD) panel.with(rows(t, w));
        return panel.paint(p -> plate(p, t, w, panel.height()));
    }

    private Node rows(Theme t, int w) {
        if (!found.isEmpty()) return results(t, w);
        Node rows = Node.column().width(w);
        if (!open) return rows;
        rows.with(layer(t, w, Thing.GUILD, "Guilds", map.lands(), null, () -> map.lands(!map.lands())));
        for (Layer layer : Layer.values()) rows.with(layer(t, w, layer.thing, layer.label, map.shows(layer), layer, () -> map.show(layer, !map.shows(layer))));
        return rows.with(Node.stack().size(w, 3));
    }

    private Node layers(Theme t, int w, Runnable turn) {
        Node node = Node.stack().size(w, 18).key("layers").says("Layers", "Button", open ? "open" : "", "").act(turn);
        return node.paint(p -> {
            p.text("Layers", 6, 5, w, open || ui.within(node) ? Theme.WHITE : t.quiet);
            if (open) p.line(6, 15, w - 12, 1);
            if (ui.focused(node)) p.focus(2, 0, w - 4, 17);
        });
    }

    private Node layer(Theme t, int w, Thing icon, String label, boolean on, Layer layer, Runnable turn) {
        int here = counts[layer == null ? 0 : layer.ordinal() + 1];
        String many = !on ? "off" : here == 0 ? "" : Integer.toString(here);
        Node row = Node.stack().size(w, 18).key("layer " + label).says(label, "Layer", on ? "on, " + here + " in view" : "off", "").hue(icon.mark.hue).act(() -> {
            turn.run();
            keep();
        });
        return row.paint(p -> {
            boolean lit = ui.within(row);
            if (lit) new Parts(ui).ground(p, 3, 0, w - 6, 17, false);
            p.thing(icon, 13 - icon.wide / 2, 9 - icon.tall / 2, on ? 1 : .3);
            p.text(label, 24, 5, w - 60, !on ? t.trimLit : lit ? Theme.WHITE : t.soft);
            p.text(many, w - 9 - p.width(many), 5, 40, on ? t.quiet : t.trimLit);
            if (ui.focused(row)) p.focus(3, 0, w - 6, 17);
        });
    }

    private void keep() {
        StringBuilder out = new StringBuilder(open ? "open" : "shut");
        if (!map.lands()) out.append(",guilds");
        for (Layer layer : Layer.values()) if (!map.shows(layer)) out.append(',').append(layer.label.toLowerCase(java.util.Locale.ROOT));
        Settings.MAP_LIST.set(out.toString());
    }

    private void recall() {
        List<String> off = List.of(Settings.MAP_LIST.get().split(","));
        open = off.getFirst().equals("open");
        if (map.lands() == off.contains("guilds")) map.lands(!off.contains("guilds"));
        for (Layer layer : Layer.values()) if (map.shows(layer) == off.contains(layer.label.toLowerCase(java.util.Locale.ROOT))) map.show(layer, !map.shows(layer));
    }

    private boolean recount() {
        if (!open || numbered == map.world() && System.nanoTime() - counted < 250_000_000L) return false;
        numbered = map.world();
        counted = System.nanoTime();
        boolean changed = false;
        for (int i = 0; i < counts.length; i++) {
            int now = map.count(i == 0 ? null : Layer.values()[i - 1]);
            changed |= now != counts[i];
            counts[i] = now;
        }
        return changed;
    }

    private Layer pointed() {
        if (open && found.isEmpty()) for (Layer layer : Layer.values()) if (ui.on("layer " + layer.label)) return layer;
        return null;
    }

    private Node owner(Land land, Theme t) {
        Owners.Guild guild = map.owners().owner(land.name());
        Owners.Hold hold = map.owners().of(land.name());
        String who = guild.name() + " [" + guild.prefix() + "]", how = (hold.hq() ? "Headquarters" : "") + (hold.hq() && hold.since() > 0 ? ", " : "") + (hold.since() > 0 ? "for " + Owners.ago(hold.since(), System.currentTimeMillis() / 1000) : "");
        int w = 16 + Math.max(ui.type().width(land.name(), false), Math.max(ui.type().width(who, false), ui.type().width(how, false))), h = how.isEmpty() ? 31 : 42;
        return Node.stack().at(EDGE + 25, ui.pageHigh() - TOP - 2 - h).size(w, h).key("owner").paint(p -> {
            plate(p, t, w, h);
            p.text(land.name(), 8, 7, w - 16, Theme.WHITE);
            p.text(who, 8, 18, w - 16, Theme.readable(0xFF000000 | guild.color(), t.ink));
            if (!how.isEmpty()) p.text(how, 8, 29, w - 16, t.soft);
        });
    }

    private Node results(Theme t, int w) {
        Catalogue all = data.catalogue();
        Node list = Node.column().pad(3, 3).width(w).key("results");
        int first = picked();
        for (int i = 0; i < fitting(); i++) {
            int at = i, id = found.get(i);
            Spot spot = spot(all, id);
            Node row = Node.stack().size(w - 6, 16).key("result " + i).says(spot.name(), "Place", spot.sub(), "").act(() -> go(id));
            list.with(row.paint(p -> {
                if (at == first) p.box(0, 0, w - 6, 16).cut(2).fill(alpha(t.lit, .85));
                Thing mark = all.kind(id) == Kind.TERRITORY ? Thing.GUILD : map.world().thing(spot);
                p.thing(mark, 10 - mark.wide / 2, 8 - mark.tall / 2);
                p.text(spot.name(), 21, 4, w - 30, at == first || ui.on("result " + at) ? Theme.WHITE : t.soft);
            }));
        }
        return list;
    }

    private Node names(Theme t, List<Spot> spots) {
        int rows = Math.min(spots.size(), ROOM), more = spots.size() - rows, w = 0;
        String rest = more == 0 ? "" : "and " + more + " more";
        for (int i = 0; i < rows; i++) w = Math.max(w, ui.type().width(spots.get(i).name(), false) + 32);
        int wide = Math.max(w, ui.type().width(rest, false) + 16), h = 6 + rows * 15 + (more == 0 ? 0 : 13);
        return Node.stack().at(EDGE + 25, ui.pageHigh() - TOP - 2 - h).size(wide, h).key("names").paint(p -> {
            plate(p, t, wide, h);
            for (int i = 0; i < rows; i++) {
                Thing thing = map.world().thing(spots.get(i));
                p.thing(thing, 13 - thing.wide / 2, 10 + i * 15 - thing.tall / 2);
                p.text(spots.get(i).name(), 24, 6 + i * 15, wide - 30, Theme.WHITE);
            }
            if (more > 0) p.text(rest, 8, 6 + rows * 15, wide - 12, t.quiet);
        });
    }

    private Node group(Parts parts, Theme t, Layout.Mark mark) {
        List<Spot> spots = mark.spots();
        Node rows = Node.column().width(CARD - 6).key("group");
        int shown = Math.min(spots.size(), ROOM);
        for (int i = 0; i < spots.size(); i++) {
            Spot spot = spots.get(i);
            Node row = Node.stack().size(CARD - 6, 17).key("spot " + i).says(spot.name(), "Place", spot.x() + ", " + spot.z(), "").act(() -> {
                map.choose(spot);
                ui.focusNext("button Close");
                map.view.fly(spot.x(), spot.z(), Math.max(map.view.far(), -.625), ui.now());
            });
            rows.with(row.paint(p -> {
                Thing thing = map.world().thing(spot);
                if (ui.within(row)) parts.ground(p, 0, 0, CARD - 6, 17, false);
                p.thing(thing, 11 - thing.wide / 2, 9 - thing.tall / 2);
                p.text(spot.name(), 22, 5, CARD - 34, ui.within(row) ? Theme.WHITE : t.soft);
                if (ui.focused(row)) p.focus(0, 0, CARD - 6, 17);
            }));
        }
        int h = shown * 17;
        if (spots.size() > ROOM) rows.size(CARD - 6, h).scroll();
        Node out = Node.stack().size(CARD, h + 27).key("card");
        out.paint(p -> {
            plate(p, t, CARD, h + 27);
            p.text(spots.size() + " places", 8, 8, CARD - 33, t.quiet);
        });
        return out.with(parts.key(Icon.CLOSE, "Close", false, this::shut).at(CARD - 21, 4), rows.at(3, 23));
    }

    private Node card(Parts parts, Theme t) {
        Object chosen = map.chosen();
        String name, kind;
        int x, y = 0, z;
        switch (chosen) {
            case Land land -> {
                name = land.name();
                Owners.Guild owner = map.owners().owner(land.name());
                kind = owner == null ? "Territory" : owner.name();
                x = land.x();
                z = land.z();
            }
            case Spot spot -> {
                name = spot.name();
                kind = spot.sub().replaceFirst("^(Content|Special|Npc) | other$", "");
                x = spot.x();
                y = spot.y();
                z = spot.z();
            }
            case Pins.Pin pin -> {
                name = pin.name();
                kind = "Pin";
                x = pin.x();
                y = pin.y();
                z = pin.z();
            }
            case Point point -> {
                name = "Near " + map.world().near(point.x, point.z);
                kind = "Place";
                x = point.x;
                z = point.z;
            }
            default -> throw new IllegalStateException(chosen.toString());
        }
        String title = Character.toUpperCase(name.charAt(0)) + name.substring(1), about = kind.isEmpty() ? "Place" : Character.toUpperCase(kind.charAt(0)) + kind.substring(1), where = x + ", " + z;
        Pins.Pin pin = chosen instanceof Pins.Pin own ? own : new Pins.Pin(title, x, y, z, t.b);
        boolean pinned = Pins.all().contains(pin);
        String copied = y == 0 ? x + " " + z : x + " " + y + " " + z;
        Node out = Node.stack().size(CARD, 57).key("card").says(title, "Place", where, "");
        out.paint(p -> {
            plate(p, t, CARD, 57);
            p.text(title, 8, 8, CARD - 33, Theme.WHITE);
            p.text(about, 8, 19, CARD - 41 - p.width(where), t.quiet);
            p.text(where, CARD - 27 - p.width(where), 19, 90, t.soft);
        });
        return out.with(parts.key(Icon.CLOSE, "Close", false, this::shut).at(CARD - 21, 4), Node.row(parts.button(pinned ? "Remove pin" : "Pin", Icon.PIN, Parts.Kind.MAIN, () -> {
            if (!pinned) Pins.add(pin);
            else {
                Pins.remove(pin);
                if (chosen == pin) map.choose(null);
            }
        }), parts.button("Copy", null, Parts.Kind.PLAIN, () -> ui.copy(copied))).gap(4).at(8, 32));
    }
}
