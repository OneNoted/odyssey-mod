package odyssey.hud;

import static odyssey.ui.Color.alpha;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import odyssey.ui.Icon;
import odyssey.ui.Key;
import odyssey.ui.Motion;
import odyssey.ui.Node;
import odyssey.ui.Paint;
import odyssey.ui.Parts;
import odyssey.ui.Theme;

final class Tools {
    private record Row(Icon icon, String text, Element element, Runnable act) {}
    private record Name(String text, Box box, double strength) {}

    private static final int TALL = 21, ROW = 15, PAD = 6;
    private static final Set<String> EDGE = Set.of("tool Add an element", "tool Undo", "tool Done");
    private final HudView view;
    private Parts parts;
    private List<Row> rows;
    private boolean adding, waits;
    private int atX, atY, beside, side;
    private Box bar;
    private Name name;
    private String said = "", from = "";

    Tools(HudView view) { this.view = view; }

    boolean waits() { return waits; }
    int side() { return side; }
    boolean open() { return rows != null; }
    Box bar() { return bar; }

    boolean edged() { return EDGE.contains(view.ui().focus()); }

    boolean close() {
        boolean was = open();
        if (was && !from.isEmpty()) view.ui().focusNext(from);
        from = "";
        rows = null;
        adding = false;
        said = "";
        return was;
    }

    void name(String text, Box box, double strength) { name = new Name(text, box, strength); }

    void menu(Element element, Box beside) {
        String back = view.ui().focus();
        menu(element);
        int dot = view.frame().dot();
        Box at = element == null ? bar : beside;
        atX = at.x() / dot;
        atY = at.bottom() / dot + 3;
        if (atY + rows.size() * ROW + 4 > view.ui().high()) atY = Math.max(0, at.y() / dot - 3 - rows.size() * ROW - 4);
        from = back;
        view.ui().focusNext("row " + rows.getFirst().text);
    }

    void menu(Element element) {
        close();
        atX = (int) view.ui().pointerX();
        atY = (int) view.ui().pointerY();
        rows = new ArrayList<>();
        view.choose(element);
        Hud hud = view.hud();
        if (element != null) {
            row("Hide", () -> view.show(element, false));
            row("Reset", () -> view.reset(element));
            if (!element.settings.isEmpty()) row("Settings", () -> view.settings(element));
            return;
        }
        for (int i = 0; i < Hud.SLOTS; i++) {
            int slot = i;
            rows.add(new Row(i == hud.slot() ? Icon.TICK : null, "Layout " + (i + 1), null, () -> hud.slot(slot)));
        }
        row("Copy this layout", () -> {
            view.copy();
            said = "Copied";
        });
        row("Paste a layout", () -> said = view.paste() ? "" : "Not a layout");
        row("Start over", () -> hud.set(hud.first()));
        row("HUD settings", () -> view.settings(null));
    }

    private void row(String text, Runnable act) { rows.add(new Row(null, text, null, act)); }

    private void add() {
        boolean was = adding;
        close();
        if (was) return;
        adding = true;
        rows = new ArrayList<>();
        for (Element element : view.hud().elements) if (!view.hud().layout().get(element.code).shown()) rows.add(new Row(element.icon, element.name, element, () -> view.show(element, true)));
        if (rows.isEmpty()) rows.add(new Row(null, "Everything is on", null, () -> {}));
    }

    void add(Node root) {
        parts = new Parts(view.ui());
        name = null;
        if (view.dragging()) {
            beside = 0;
            waits = false;
            root.with(names());
            return;
        }
        Element chosen = view.chosen();
        int had = beside;
        beside = 0;
        waits = false;
        Box taken = chosen == null || open() ? null : beside(root, chosen, had == chosen.code);
        edge(root, taken);
        if (open()) root.with(list());
        root.with(names());
    }

    private Node names() { return Node.stack().at(0, 0).size(view.ui().wide(), view.ui().high()).key("names").paint(this::names); }

    private Node tool(String text, String label, Runnable act) { return tool(text, label, "", act); }

    private Node tool(String text, String label, String lock, Runnable act) {
        Node node = parts.button(text, null, Parts.Kind.PLAIN, act).key("tool " + label).says(label, "Button", "", "");
        return lock.isEmpty() ? node : node.lock(lock);
    }

    private boolean lit(Node node) { return view.ui().hovered(node) || view.ui().focused(node); }
    private int width(String text) { return view.ui().type().width(text, false) - 1; }
    private static void ground(Paint p, int w, int h, double dark) { p.box(0, 0, w, h).cut(1).fill(alpha(Element.BLACK, p.theme.contrast ? 1 : dark)); }

    private Node strip(String key, Node... keys) {
        int wide = keys.length + 1;
        for (Node one : keys) wide += one.wide();
        return parts.bar(keys).key(key).size(wide, TALL);
    }

    private Node words(String text, int color) {
        int wide = width(text) + 10;
        return Node.stack().size(wide, TALL - 2).key("words " + text).paint(p -> p.text(text, 5, 6, wide, color == 0 ? p.theme.soft : color));
    }

    private Box place(Node root, Node strip, Box want) {
        int dot = view.frame().dot();
        root.with(strip.at(want.x() / dot, want.y() / dot));
        return want;
    }

    private Box box(Node strip, int x, int y) {
        int dot = view.frame().dot();
        return new Box(x / dot * dot, y / dot * dot, strip.wide() * dot, strip.high() * dot).within(view.frame());
    }

    private Box beside(Node root, Element element, boolean there) {
        Place place = view.place(element);
        Node less = tool("-", "Smaller", view.sized(element, -1) == place.percent() ? "This is the smallest" : "", () -> view.size(element, -1));
        Node more = tool("+", "Larger", view.sized(element, 1) == place.percent() ? "This is the largest" : "", () -> view.size(element, 1));
        Node back = tool("Reset", "Reset", place.equals(view.hud().first(element.code).shown(true)) ? "Nothing to reset" : "", () -> view.reset(element));
        Node[] keys = {words(element.name, Theme.WHITE), less, words(place.percent() + "%", 0), more, back, tool("Hide", "Hide", () -> view.show(element, false))};
        Node strip = strip("beside", keys);
        Box spot = view.spot(element);
        Frame f = view.frame();
        int dot = f.dot(), gap = 5 * dot, wide = strip.wide() * dot, tall = TALL * dot;
        int x = place.across() == 0 ? spot.x() - 2 * dot : place.across() == 2 ? spot.right() + 2 * dot - wide : spot.middle(true) - wide / 2, y = spot.y() - 2 * dot;
        Box[] sides = {box(strip, x, spot.bottom() + gap), box(strip, x, spot.y() - gap - tall), box(strip, spot.right() + gap, y), box(strip, spot.x() - gap - wide, y)};
        int was = side;
        side = 0;
        while (side < sides.length && view.inTheWay(sides[side])) side++;
        waits = view.landing() && !(there && side == was);
        if (waits) return null;
        beside = element.code;
        if (view.landing()) {
            strip.pace(Motion.GLIDE, true, 0, 0);
            for (Node key : keys) key.pace(Motion.GLIDE, true, 0, 0);
        }
        return place(root, strip, side < sides.length ? sides[side] : clear(sides[0], view.spots()));
    }

    private Box clear(Box want, List<Box> own) {
        Box at = Room.free(want, with(own), view.frame());
        return at.hits(with(own)) ? Room.free(want, own, view.frame()) : at;
    }

    private List<Box> with(List<Box> own) {
        List<Box> all = new ArrayList<>(own);
        for (Other other : view.others()) all.add(other.box());
        return all;
    }

    private void edge(Node root, Box taken) {
        Node undo = tool("Undo", "Undo", view.hud().can(-1) ? "" : "Nothing to undo", () -> view.key(Key.UNDO));
        Node strip = strip("edge", tool("Add", "Add an element", this::add), undo, tool("Done", "Done", view::done));
        Frame f = view.frame();
        List<Box> avoid = new ArrayList<>(view.spots());
        if (taken != null) avoid.add(taken);
        Box home = box(strip, f.w() - f.margin() - strip.wide() * f.dot(), f.h() - f.margin() - TALL * f.dot());
        if (bar == null || bar.w() != home.w() || bar.bottom() > f.h() || bar.right() > f.w() || bar.hits(with(avoid))) bar = clear(home, avoid);
        place(root, strip, bar);
    }

    private Node list() {
        int wide = 0, dot = view.frame().dot();
        boolean icons = rows.stream().anyMatch(row -> row.icon != null);
        int left = PAD + (icons ? 13 : 0);
        for (Row row : rows) wide = Math.max(wide, left + width(row.text) + PAD);
        int w = wide, h = rows.size() * ROW + 4;
        Node list = Node.stack().size(w, h).key("list").modal().paint(p -> ground(p, w, h, .92));
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            Node node = Node.stack().at(0, 2 + i * ROW).size(w, ROW).key("row " + row.text).says(row.text, "Button", "", "").ringed().act(() -> {
                close();
                row.act.run();
            });
            if (row.element != null) node.grip(view.grip(row.element));
            list.with(node.paint(p -> {
                boolean hot = lit(node);
                if (hot) p.box(2, 0, w - 4, ROW).cut(1).fill(alpha(Theme.WHITE, view.ui().pressed(node) ? .28 : .15));
                if (row.icon != null) p.mark(row.icon, PAD, (ROW - row.icon.tall) / 2, p.theme.icon(row.icon.hue));
                p.text(row.text, left, 4, w, hot ? Theme.WHITE : p.theme.soft);
            }));
        }
        int x = adding ? bar.right() / dot - w : atX, y = adding ? bar.y() / dot - h - 3 : atY;
        if (adding && y < 0) y = bar.bottom() / dot + 3;
        return list.at(Math.clamp(x, 0, Math.max(0, view.ui().wide() - w)), Math.clamp(y, 0, Math.max(0, view.ui().high() - h)));
    }

    private void names(Paint p) {
        int dot = view.frame().dot();
        if (!said.isEmpty()) {
            int wide = width(said);
            Element.text(p, said, Math.clamp(bar.right() / dot - wide, 2, view.ui().wide()), bar.y() / dot - 12, view.ui().wide(), Theme.WHITE);
        }
        if (name == null || !view.dragging() && view.chosen() != null && view.chosen().name.equals(name.text)) return;
        int wide = width(name.text), y = name.box.y() / dot - 12;
        Box held = view.dragged();
        if (y < 1 || held != null && held.hits(new Box(name.box.x(), y * dot, wide * dot, 9 * dot))) y = name.box.bottom() / dot + 5;
        if (held != null && held.hits(new Box(name.box.x(), y * dot, wide * dot, 9 * dot))) return;
        Element.text(p, name.text, Math.clamp(name.box.x() / dot, 2, Math.max(2, view.ui().wide() - wide - 2)), y, view.ui().wide(), name.strength < .5 ? Element.GREY : Theme.WHITE);
    }
}
