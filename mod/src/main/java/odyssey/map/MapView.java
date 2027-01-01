package odyssey.map;

import static odyssey.ui.Color.alpha;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import odyssey.home.Rehearsal;
import odyssey.lookup.Catalogue;
import odyssey.lookup.Catalogue.Kind;
import odyssey.lookup.Library;
import odyssey.map.Owners.Guild;
import odyssey.map.Owners.Hold;
import odyssey.map.Owners.Resource;
import odyssey.map.World.Land;
import odyssey.map.World.Layer;
import odyssey.map.World.Spot;
import odyssey.settings.Settings;
import odyssey.ui.Edit;
import odyssey.ui.Icon;
import odyssey.ui.Key;
import odyssey.ui.Kit;
import odyssey.ui.Node;
import odyssey.ui.Parts;
import odyssey.ui.Theme;
import odyssey.ui.Thing;
import odyssey.ui.Ui;

public final class MapView implements Ui.View {
    private enum Panel { SHUT, LAYERS, GUILDS }
    private record Point(int x, int z) {}

    private static final int EDGE = 8, GAP = 5, PANEL = 190, CARD = 176, ROW = 16, FACT = 11, STEP = 60, ROOM = 8, STEPS = 5, KEEP = 250_000_000;
    private static final float TWICE = .3f;
    private static final int LAND = 0xFF6FA05A;
    private static boolean prepared;
    private final WorldMap map;
    private final Edit query = new Edit(48, text -> search());
    private final List<Object> found = new ArrayList<>();
    private Library.Snapshot data = Library.snapshot();
    private int[] hits = new int[0];
    private Panel panel = Panel.SHUT;
    private long looked;
    private int picked;
    private float clicked = -1;
    private double lastX = -1, lastY, lastFar, lastAtX, lastAtZ;
    private boolean moved;
    private Node area;
    private Ui ui;
    private String land = "";
    private Theme t;

    public MapView() { this(WorldMap.get()); }

    private MapView(WorldMap map) { this.map = map; }

    public static void prepare() {
        if (prepared) return;
        prepared = true;
        Library.Snapshot nothing = new Library.Snapshot(null, null, null, null, 0);
        Rehearsal.of(Theme.WHITE, Theme.WHITE, List.of(() -> new MapView(new WorldMap(() -> nothing))));
    }

    @Override
    public String title() { return "Map"; }

    @Override
    public String typing() { return "query"; }

    @Override
    public boolean stale() {
        if (ui == null) return true;
        if (ui.plain()) return false;
        if (!land.equals(Settings.MAP_LAND.get() ? Terrain.state() : "")) return true;
        Layer pointed = null;
        if (panel == Panel.LAYERS && found.isEmpty()) for (Layer layer : Layer.values()) if (layer != Layer.GUILDS && ui.on(layer.key)) pointed = layer;
        map.point(pointed);
        boolean changed = map.tick(ui);
        if (map == WorldMap.known() && map.shows(Layer.GUILDS) && Claims.known() != null) WorldMap.owned(Claims.known().look(System.nanoTime()));
        if (!query.text().isBlank() && data.version() != Library.snapshot().version()) {
            search();
            changed = true;
        }
        double x = ui.pointerX(), y = ui.pointerY(), atX = map.view.x(), atZ = map.view.z(), far = map.view.far();
        moved |= atX != lastAtX || atZ != lastAtZ || far != lastFar;
        if (moved && panel == Panel.LAYERS && System.nanoTime() - looked > KEEP) {
            looked = System.nanoTime();
            moved = false;
            changed = true;
        }
        if (map.view.held() || x == lastX && y == lastY && atX == lastAtX && atZ == lastAtZ && far == lastFar) return changed;
        lastX = x;
        lastY = y;
        lastAtX = atX;
        lastAtZ = atZ;
        lastFar = far;
        return changed | map.hover(area != null && ui.hovered(area) ? map.under(x - area.left(), y - area.top()) : null);
    }

    private void search() {
        found.clear();
        picked = -1;
        data = Library.snapshot();
        String text = query.text().strip().toLowerCase(Locale.ROOT);
        if (text.isEmpty()) return;
        for (Guild guild : map.owners().guilds()) {
            if (guild.prefix().toLowerCase(Locale.ROOT).equals(text) || guild.name().toLowerCase(Locale.ROOT).contains(text)) found.add(guild);
        }
        if (data.search() == null) return;
        Catalogue all = data.catalogue();
        if (hits.length < all.size()) hits = new int[all.size()];
        int count = data.search().run(query.text(), hits);
        for (int i = 0; i < count; i++) {
            Object place = place(all, hits[i]);
            if (place != null) found.add(place);
        }
    }

    private Object place(Catalogue all, int id) {
        if (all.kind(id) == Kind.TERRITORY) return map.world().named.get(all.name(id));
        Layer layer = Layer.of(all.kind(id), all.sub(id));
        if (layer == null) return null;
        return all.details(id).sources().stream().filter(Catalogue.Source::placed).findFirst()
            .map(at -> new Spot(id, all.name(id), all.sub(id), layer, at.x(), at.y(), at.z())).orElse(null);
    }

    private int rows() { return Math.max(3, (ui.high() - Kit.HEAD - 40) / ROW); }
    private int fitting() { return Math.min(found.size(), rows()); }

    private int picked() {
        String held = ui.focus();
        boolean row = held.startsWith("result ");
        if (row || picked >= 0) for (int i = 0; i < fitting(); i++) if (ui.on("result " + i)) return i;
        return Math.min(fitting() - 1, row ? Integer.parseInt(held.substring(7)) : Math.max(0, picked));
    }

    private int beside() { return Kit.MARGIN + 1 + GAP + (panel == Panel.SHUT && query.text().isEmpty() ? 0 : PANEL + GAP); }

    private void clear() {
        boolean card = map.chosen() != null, list = panel != Panel.SHUT;
        map.view.aside((card || list ? PANEL + GAP : 0) + (card && list ? CARD + GAP : 0));
    }

    private void go(Object to) {
        map.choose(to);
        query.set("");
        found.clear();
        clear();
        double far = map.view.far();
        switch (to) {
            case Guild guild -> map.frame(guild, ui.now());
            case Land land -> map.view.show(land.x(), land.z(), Math.max(far, -.875), ui.now());
            case Spot spot -> map.view.show(spot.x(), spot.z(), Math.max(far, -.625), ui.now());
            default -> {}
        }
        ui.focusNext("button Close");
    }

    private void shut() {
        map.choose(null);
        ui.focusNext("query");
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
            case PAGE_UP, PAGE_DOWN -> map.view.zoom(key == Key.PAGE_UP ? 1 : -1, now);
            case UP, DOWN -> {
                int way = key == Key.UP ? -1 : 1;
                if (!ui.focus().isEmpty() && !ui.focus().equals("query")) return false;
                if (free) map.view.pan(0, way * STEP, now);
                else {
                    picked = Math.clamp(picked() + way, 0, Math.max(0, fitting() - 1));
                    ui.park();
                }
            }
            case ENTER -> {
                if (!found.isEmpty()) go(found.get(picked()));
                return !free;
            }
            default -> {
                if (!free) return false;
                if (key == Key.HOME) map.view.home(now);
                else if (key == Key.LEFT || key == Key.RIGHT) map.view.pan(key == Key.LEFT ? -STEP : STEP, 0, now);
                else return false;
            }
        }
        return true;
    }

    private void click() {
        double x = ui.pointerX() - area.left(), y = ui.pointerY() - area.top();
        float now = ui.now();
        boolean twice = now - clicked < TWICE;
        clicked = twice ? -1 : now;
        if (twice) {
            map.view.zoom(1, x, y, now);
            return;
        }
        Object under = map.under(x, y);
        if (under instanceof Layout.Mark mark && mark.count() > ROOM && map.view.far() < View.CLOSEST - .1) {
            map.view.fly(mark.x(), mark.z(), map.view.far() + 1.5, now);
            return;
        }
        map.choose(under != null ? under : new Point((int) Math.floor(map.view.worldX(x)), (int) Math.floor(map.view.worldZ(y))));
        ui.focusNext("button Close");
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
        t = ui.theme();
        clear();
        Parts parts = new Parts(ui);
        int rim = Kit.MARGIN + 1, wide = ui.wide() - 2 * rim, tall = ui.high() - 2 * rim, first = Kit.HEAD + GAP;
        area = Node.stack().at(rim, rim).size(wide, tall).key("map").says("World map", "Map", "", "Drag to move, scroll to zoom").grip(map.view).act(this::click);
        List<Node> over = new ArrayList<>();
        area.paint(p -> {
            map.paint(p, 0, 0, wide, tall);
            for (int i = 0; i < over.size(); i++) map.cover(i, over.get(i).left(), over.get(i).top(), over.get(i).width(), over.get(i).height());
        });
        Node bar = Node.column(Kit.top(ui)).size(ui.wide() - 2 * Kit.MARGIN, Kit.STRIP).at(Kit.MARGIN, Kit.MARGIN);
        bar.under(p -> p.box(1, 1, wide, Kit.STRIP - 1).fill(alpha(t.dusk, t.contrast ? 1 : .92)));
        if (ui.plain()) return parts.window(area, bar);
        Node window = parts.window(area, bar, panel(parts).at(ui.wide() - rim - GAP - PANEL, first));
        WorldMap.Player me = WorldMap.player();
        Node aim = me == null ? null : parts.key(Icon.AIM, "Where I am", false, () -> map.view.show(me.x(), me.z(), -.375, ui.now()));
        Node closer = parts.key(Icon.PLUS, "Closer", false, () -> map.view.zoom(1, ui.now())), away = parts.key(Icon.MINUS, "Further away", false, () -> map.view.zoom(-1, ui.now()));
        window.with(parts.tower(closer, away, aim).at(EDGE, ui.high() - 7 - (me == null ? 41 : 61)));
        if (map.chosen() != null && query.text().isEmpty()) window.with(card(parts).at(ui.wide() - beside() - CARD, panel == Panel.SHUT ? first + 29 : first));
        Node hint = hint(parts);
        land = Settings.MAP_LAND.get() ? Terrain.state() : "";
        if (hint == null && !land.isEmpty()) hint = Node.row(Node.text(land, t.quiet)).pad(7, 5).under(p -> Kit.plate(p, ui.type().width(land, false) + 13, 17)).height(17);
        if (hint != null) window.with(hint.at(EDGE + 25, ui.high() - 7 - hint.high()));
        for (Node kid : window.kids()) if (kid != area) over.add(kid);
        return window;
    }

    private static Node plate(int wide, List<Node> kids) {
        kids.removeIf(Objects::isNull);
        int tall = 6 + kids.stream().mapToInt(Node::high).sum();
        return Node.column(kids.toArray(Node[]::new)).pad(3, 3).size(wide, tall).under(p -> Kit.plate(p, wide, tall));
    }

    private Node row(String key, String role, String state, Object mark, String text, String end, boolean on, boolean lit, Runnable act) {
        Node row = Node.stack().height(ROW).fill().key(key).act(act);
        if (act != null) row.says(text, role, state, "");
        return row.paint(p -> {
            boolean hot = lit || act != null && (ui.on(key) || ui.focused(row));
            int w = row.width(), color = !on ? t.faint : hot ? Theme.WHITE : t.soft;
            if (lit || hot && query.text().isBlank()) Kit.ground(p, 0, 0, w, ROW, lit);
            if (mark instanceof Thing thing) p.thing(thing, 10 - thing.wide / 2, 8 - thing.tall / 2, on ? 1 : .3);
            else p.box(6, 4, 8, 8).fill((Integer) mark);
            p.text(text, 21, 4, w - 28 - p.width(end), color);
            p.text(end, w - 5 - p.width(end), 4, w, on ? t.quiet : t.faint);
            if (ui.focused(row)) p.focus(3, 3, w - 6, ROW - 6);
        });
    }

    private Node row(String key, Object what, boolean lit, Runnable act) {
        return switch (what) {
            case Guild guild -> row(key, "Guild", "", guild.shown(), guild.name(), Integer.toString(map.owners().count(guild)), true, lit, act);
            case Land land -> {
                Guild owner = map.owners().owner(land.name());
                yield row(key, "Territory", "", owner == null ? t.faint : owner.shown(), land.name(), owner == null ? "" : owner.prefix(), true, lit, act);
            }
            case Spot spot -> row(key, "Place", spot.x() + ", " + spot.z(), map.world().thing(spot), spot.name(), "", true, lit, act);
            default -> throw new IllegalStateException(what.toString());
        };
    }

    private Node panel(Parts parts) {
        Node layers = word("layers", "Layers", Panel.LAYERS), guilds = word("guilds", "Guilds", Panel.GUILDS);
        Node field = parts.field("query", "Search", Icon.SEARCH, PANEL - 12 - layers.wide() - guilds.wide(), query, "");
        List<Node> rows = new ArrayList<>(List.of(Node.row(field, layers, guilds).gap(3).height(18)));
        if (!query.text().isBlank()) for (int i = 0; i < fitting(); i++) {
            Object at = found.get(i);
            rows.add(row("result " + i, at, i == picked(), () -> go(at)));
        }
        else if (panel == Panel.LAYERS) {
            List<Node> layered = new ArrayList<>();
            for (Layer layer : Layer.values()) {
                boolean on = map.shows(layer);
                int here = map.count(layer);
                String end = !on ? "off" : here == 0 ? "" : Integer.toString(here);
                layered.add(row(layer.key, "Layer", on ? "on, " + here + " in view" : "off", layer.thing, layer.label, end, on, false, () -> {
                    map.show(layer, !on);
                    keep();
                }));
            }
            boolean ground = Settings.MAP_LAND.get();
            layered.add(row("layer Land", "Layer", ground ? "on" : "off", LAND, "Land", ground ? "" : "off", ground, false, () -> Settings.MAP_LAND.set(!ground)));
            Node tints = tints(parts);
            rows.add(list(layered, (ui.high() - Kit.HEAD - GAP - 24 - tints.high() - Kit.MARGIN) / ROW));
            rows.add(tints);
        } else if (panel == Panel.GUILDS) rows.add(guilds());
        return plate(PANEL, rows);
    }

    private Node word(String key, String label, Panel opens) {
        Node node = Node.stack().size(ui.type().width(label, false) + 11, 17).key(key).says(label, "Button", panel == opens ? "open" : "", "").act(() -> {
            panel = panel == opens ? Panel.SHUT : opens;
            keep();
        });
        return node.paint(p -> {
            boolean on = panel == opens;
            if (on || ui.within(node)) Kit.ground(p, 1, 0, node.width() - 1, 17, on);
            p.text(label, 6, 5, node.width() - 6, on || ui.within(node) ? Theme.WHITE : t.quiet);
            if (ui.focused(node)) p.focus(4, 3, node.width() - 7, 11);
        });
    }

    private Node tints(Parts parts) {
        List<Node> keys = new ArrayList<>();
        for (WorldMap.Tint tint : WorldMap.Tint.values()) keys.add(parts.key(tint.icon, tint.label, map.tint() == tint, () -> {
            map.tint(tint);
            keep();
        }));
        return Node.row(Node.text("Colour by", t.soft), Node.space(), parts.bar(keys.toArray(Node[]::new))).center().pad(6, 0).height(25).fill();
    }

    private Node guilds() {
        Owners owners = map.owners();
        List<Guild> all = owners.guilds().stream().filter(guild -> owners.count(guild) > 0).sorted(Comparator.comparingInt(guild -> -owners.count(guild))).toList();
        return list(all.stream().map(guild -> row("guild " + guild.prefix(), guild, guild.equals(map.chosen()), () -> {
            if (guild.equals(map.chosen())) shut();
            else go(guild);
        })).toList(), rows());
    }

    private Node list(List<Node> all, int most) {
        int shown = Math.min(all.size(), most);
        boolean scrolls = shown < all.size() && (map.chosen() == null || map.chosen() instanceof Guild);
        Node list = Node.column((scrolls ? all : all.subList(0, shown)).toArray(Node[]::new)).fill().height(shown * ROW).key("list");
        return scrolls ? list.scroll() : list;
    }

    private void keep() {
        StringBuilder out = new StringBuilder(panel == Panel.LAYERS ? "open" : "shut");
        for (Layer layer : Layer.values()) if (!map.shows(layer)) out.append(',').append(layer.label.toLowerCase(Locale.ROOT));
        Settings.MAP_LIST.set(out.append(",by").append(map.tint().label.toLowerCase(Locale.ROOT)).toString());
    }

    private void recall() {
        List<String> kept = List.of(Settings.MAP_LIST.get().split(","));
        panel = kept.getFirst().equals("open") ? Panel.LAYERS : Panel.SHUT;
        for (Layer layer : Layer.values()) map.show(layer, !kept.contains(layer.label.toLowerCase(Locale.ROOT)));
        for (WorldMap.Tint tint : WorldMap.Tint.values()) if (kept.contains("by" + tint.label.toLowerCase(Locale.ROOT))) map.tint(tint);
    }

    private Node line(String label, String value, int left, int right) { return Node.row(Node.text(label, left), Node.space(), Node.text(value, right)).pad(5, 0).height(FACT).fill(); }

    private Node head(String title, Thing thing, int hue, Runnable shut, Parts parts, Node... lines) {
        boolean bold = ui.type().width(title, true) < CARD - 34 - (thing == null ? 0 : 15);
        Node name = Node.text(title, Theme.WHITE);
        Node top = Node.row(thing == null ? null : parts.thing(thing, 1, 1), bold ? name.bold() : name, Node.space(), shut == null ? null : parts.key(Icon.CLOSE, "Close", false, shut)).gap(3).center().pad(5, 0).height(shut == null ? 15 : 21).fill();
        int tall = top.high() + Arrays.stream(lines).filter(Objects::nonNull).mapToInt(Node::high).sum() + 3;
        return Node.column(top).with(lines).height(tall).fill().under(p -> p.box(0, 0, CARD - 6, tall).fill(alpha(hue, p.theme.contrast ? 0 : .16)));
    }

    private Node head(Land land, Runnable shut, Parts parts) {
        Hold hold = map.owners().of(land.name());
        Guild guild = map.owners().owner(land.name());
        if (guild == null) return head(land.name(), null, 0, shut, parts);
        long now = WorldMap.now(), safe = hold.safe(now);
        String held = hold.since() == 0 ? "" : "Held " + Owners.ago(hold.since(), now);
        return head(land.name(), hold.hq() ? Thing.GUILD : null, guild.shown(), shut, parts, line(guild.name(), guild.prefix(), guild.shown(), guild.shown()),
            hold.since() == 0 ? null : line(held, safe > 0 ? "Safe " + Owners.time(safe) : "", t.quiet, t.b));
    }

    private Node levels(Hold hold) {
        if (hold.treasury() < 0 && hold.defences() < 0) return null;
        return Node.row(level("Treasury", hold.treasury()), Node.space(), level("Defences", hold.defences())).pad(5, 5).height(27).fill();
    }

    private Node level(String label, int level) {
        return Node.stack().size(STEPS * 15 - 2, 17).paint(p -> {
            p.text(label, 0, 0, STEPS * 15, t.quiet);
            for (int i = 0; i < STEPS; i++) {
                p.box(i * 15, 11, 13, 5).fill(i <= level ? Owners.HEAT[level] : t.track);
                if (i <= level && !t.contrast) p.box(i * 15, 11, 13, 1).fill(alpha(Theme.WHITE, .3));
            }
        });
    }

    private Node stock(Resource one, Hold hold) {
        int made = hold.made(one), stored = hold.stored(one), limit = hold.limit(one);
        Node row = Node.stack().height(19).fill();
        return row.paint(p -> {
            int wide = row.width() - 26;
            String kept = Owners.amount(stored) + " / " + Owners.amount(limit);
            p.thing(one.thing, 10 - one.thing.wide / 2, 9 - one.thing.tall / 2);
            if (made > 0) p.text("%,d/h".formatted(made), 21, 3, wide, t.soft);
            p.text(kept, 21 + wide - p.width(kept), 3, wide, t.quiet);
            p.box(21, 13, wide, 2).fill(t.track);
            if (stored > 0) p.box(21, 13, Math.clamp((long) wide * stored / limit, 1, wide), 2).fill(one.color);
        });
    }

    private Node hint(Parts parts) {
        List<Node> rows = new ArrayList<>();
        List<Spot> spots = map.hovered() instanceof Layout.Mark mark ? mark.spots() : map.hovered() instanceof Spot spot ? List.of(spot) : List.of();
        for (Spot spot : spots.subList(0, Math.min(ROOM, spots.size()))) rows.add(row("", spot, false, null));
        if (spots.size() > ROOM) rows.add(line("and " + (spots.size() - ROOM) + " more", "", t.quiet, t.quiet));
        if (map.hovered() instanceof Land land && land != map.chosen()) {
            Hold hold = map.owners().of(land.name());
            rows.add(head(land, null, parts));
            rows.add(levels(hold));
            for (Resource one : Resource.values()) if (hold.made(one) > 0) rows.add(row("", "", "", one.thing, "%,d/h".formatted(hold.made(one)), "", true, false, null));
        }
        int wide = spots.stream().mapToInt(spot -> ui.type().width(spot.name(), false) + 34).max().orElse(CARD);
        return rows.isEmpty() ? null : plate(wide, rows);
    }

    private Node card(Parts parts) {
        Object chosen = map.chosen();
        List<Node> out = new ArrayList<>(), rows = new ArrayList<>();
        Pins.Pin pin = switch (chosen) {
            case Land land -> {
                Hold hold = map.owners().of(land.name());
                out.add(head(land, this::shut, parts));
                out.add(levels(hold));
                for (Resource one : Resource.values()) if (hold.limit(one) > 0 && (hold.made(one) > 0 || hold.stored(one) * 10 >= hold.limit(one))) rows.add(stock(one, hold));
                if (!rows.isEmpty()) rows.add(Node.stack().height(5));
                List<Land> way = map.world().route(land, map.owners());
                Land seat = way.size() > 1 ? way.getLast() : null;
                if (seat != null) rows.add(row("land " + seat.name(), "Headquarters", "", Thing.GUILD, seat.name(), way.size() - 1 + " away", true, false, () -> go(seat)));
                for (String link : land.links()) {
                    Land next = map.world().named.get(link);
                    if (next != null && next != seat) rows.add(row("land " + link, next, false, () -> go(next)));
                }
                yield new Pins.Pin(land.name(), land.x(), 0, land.z(), t.b);
            }
            case Guild guild -> {
                int count = map.owners().count(guild);
                out.add(head(guild.name(), null, guild.shown(), this::shut, parts, line(guild.prefix(), count + (count == 1 ? " territory" : " territories"), guild.shown(), t.quiet)));
                for (Land land : map.world().lands) {
                    if (map.owners().of(land.name()).hq() && guild.equals(map.owners().owner(land.name()))) rows.add(row("land " + land.name(), "Headquarters", "", Thing.GUILD, land.name(), "", true, false, () -> go(land)));
                }
                yield null;
            }
            case Layout.Mark mark -> {
                out.add(head(mark.count() + " places", null, 0, this::shut, parts));
                for (int i = 0; i < mark.count(); i++) {
                    Spot spot = mark.spots().get(i);
                    rows.add(row("spot " + i, spot, false, () -> go(spot)));
                }
                yield null;
            }
            case Spot spot -> {
                String kind = spot.sub().replaceFirst("^(Content|Special|Npc) | other$", "");
                Thing thing = map.world().thing(spot);
                out.add(head(spot.name(), thing, thing.glow, this::shut, parts, line(kind.isEmpty() ? "Place" : Character.toUpperCase(kind.charAt(0)) + kind.substring(1), "", t.quiet, t.quiet)));
                yield new Pins.Pin(spot.name(), spot.x(), spot.y(), spot.z(), t.b);
            }
            case Pins.Pin own -> own;
            case Point point -> new Pins.Pin("Near " + map.world().near(point.x, point.z), point.x, 0, point.z, t.b);
            default -> throw new IllegalStateException(chosen.toString());
        };
        if (out.isEmpty()) out.add(head(pin.name(), Thing.PIN, Thing.PIN.glow, this::shut, parts));
        int all = rows.stream().mapToInt(Node::high).sum(), left = ui.high() - Kit.HEAD - 72 - out.stream().filter(Objects::nonNull).mapToInt(Node::high).sum();
        Node list = Node.column(rows.toArray(Node[]::new)).fill().height(Math.min(all, Math.max(2 * ROW, left))).key("card");
        if (all > 0) out.add(all > list.high() ? list.scroll() : list);
        if (pin != null) out.add(buttons(parts, pin));
        return plate(CARD, out);
    }

    private Node buttons(Parts parts, Pins.Pin pin) {
        boolean pinned = Pins.all().contains(pin);
        String at = pin.y() == 0 ? pin.x() + " " + pin.z() : pin.x() + " " + pin.y() + " " + pin.z();
        return Node.row(parts.button(pinned ? "Unpin" : "Pin", Icon.PIN, Parts.Kind.MAIN, () -> {
            if (!pinned) Pins.add(pin);
            else Pins.remove(pin);
            if (pinned && map.chosen() == pin) map.choose(null);
        }), parts.button(pin.x() + ", " + pin.z(), Icon.COPY, Parts.Kind.PLAIN, () -> ui.copy(at)).tip("Copy")).gap(4).pad(3, 3).height(25).fill();
    }
}
