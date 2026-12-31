package odyssey.hud;

import static odyssey.ui.Color.alpha;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import odyssey.ui.Grip;
import odyssey.ui.Key;
import odyssey.ui.Motion;
import odyssey.ui.Node;
import odyssey.ui.Paint;
import odyssey.ui.Theme;
import odyssey.ui.Ui;

public final class HudView implements Ui.View {
    public interface Outside {
        List<Box> taken();

        default List<Other> others() { return List.of(); }

        int scale();

        void settings(String about);

        void done();
    }

    private static final int REACH = 4, HANDLE = 9;
    private static final float DUSK = .3f;
    private static final double CATCH = .8;
    private final Hud hud;
    private final Outside outside;
    private final List<Element> shown = new ArrayList<>();
    private final Drag[] drags;
    private final List<Integer> before = new ArrayList<>();
    private final List<Box> seen = new ArrayList<>();
    private final Map<Integer, Float> dawns = new HashMap<>();
    private Box[] rest = {}, spots = {};
    private List<Box> taken = List.of();
    private List<Other> others = List.of();
    private List<Magnets.Guide> guides = List.of();
    private int scale;
    private Frame f;
    private Ui ui;
    private Drag drag;
    private final Stretch[] stretches;
    private Element stretching;
    private int stretched;
    private boolean handle;
    private Tools tools;
    private int chosen;
    private float quiet, lands;
    private boolean drawn;

    public HudView(Hud hud, Outside outside) {
        this.hud = hud;
        this.outside = outside;
        drags = hud.elements.stream().map(Drag::new).toArray(Drag[]::new);
        stretches = hud.elements.stream().map(Stretch::new).toArray(Stretch[]::new);
        tools = new Tools(this);
    }

    private final class Drag implements Grip {
        private final Element element;
        private double x, y;
        private Box from;
        private boolean moved;

        Drag(Element element) { this.element = element; }

        @Override
        public void take(float now) {
            chosen = element.code;
            moved = false;
            int at = shown.indexOf(element);
            if (at >= 0) from = spots[at];
            else {
                element.size(ui.type(), hud.layout().get(element.code).across());
                int unit = f.unit(hud.layout().get(element.code).percent()), w = element.wide * unit, h = element.tall * unit;
                from = new Box((int) (ui.pointerX() * f.dot()) - w / 2, (int) (ui.pointerY() * f.dot()) - h / 2, w, h);
            }
            x = from.x();
            y = from.y();
        }

        @Override
        public void pull(double dx, double dy, float now) {
            if (from == null) return;
            x += dx * f.dot();
            y += dy * f.dot();
            if (!moved && Math.hypot(x - from.x(), y - from.y()) < 2 * f.dot()) return;
            moved = true;
            drag = this;
            tools.close();
            ui.invalidate();
        }

        @Override
        public void leave(float now) {
            if (moved) commit(element, pulled().landing());
            if (moved) land();
            drag = null;
            from = null;
            moved = false;
            ui.invalidate();
        }

        @Override
        public void zoom(double lines, double atX, double atY, float now) { size(element, (int) Math.signum(lines)); }

        Magnets.Pull pulled() { return new Magnets(f, beside(element), taken, ui.shifted() ? 0 : REACH).pull(from.to((int) Math.round(x), (int) Math.round(y))); }
    }

    boolean landing() { return drag == null && ui.now() < lands; }
    private void land() { lands = ui.now() + Motion.length(Motion.GLIDE); }

    private final class Stretch implements Grip {
        private final Element element;
        private Box from;
        private int unit, percent;
        private double x, y;
        private Layout before;

        Stretch(Element element) { this.element = element; }

        @Override
        public void take(float now) {
            chosen = element.code;
            before = hud.layout();
            percent = before.get(element.code).percent();
            unit = f.unit(percent);
            from = spot(element);
            x = y = 0;
            handle = true;
        }

        @Override
        public void pull(double dx, double dy, float now) {
            if (from == null) return;
            x += dx * f.dot();
            y += dy * f.dot();
            Place place = before.get(element.code);
            double wide = (place.across() == 2 ? -x : x) / from.w(), tall = (place.down() == 2 ? -y : y) / from.h();
            double wanted = unit * (1 + (Math.abs(wide) > Math.abs(tall) ? wide : tall) * (place.across() == 1 && Math.abs(wide) > Math.abs(tall) ? 2 : 1));
            int next = Math.abs(wanted - f.dot()) < CATCH ? f.dot() : (int) Math.round(wanted);
            stretched = f.percent(Math.clamp(next, f.smallest(), f.dot() * 2));
            if (stretching != null || stretched != percent) stretching = element;
            ui.invalidate();
        }

        @Override
        public void leave(float now) {
            if (stretching != null) {
                stretching = null;
                resize(element, stretched);
            }
            handle = false;
            from = null;
            ui.invalidate();
        }

        @Override
        public void zoom(double lines, double atX, double atY, float now) { size(element, (int) Math.signum(lines)); }
    }

    private List<Box> beside(Element held) {
        List<Box> out = new ArrayList<>(rest.length);
        for (int i = 0; i < rest.length; i++) if (shown.get(i) != held) out.add(rest[i]);
        return out;
    }

    private void commit(Element element, Box to) {
        Layout next = hud.layout().with(element.code, Place.of(to, f, hud.layout().get(element.code).percent()));
        int at = shown.indexOf(element);
        Box[] wanted = rest.clone();
        if (at < 0) {
            wanted = Arrays.copyOf(rest, rest.length + 1);
            at = rest.length;
        }
        wanted[at] = to;
        hud.set(settled(next, wanted, at));
    }

    private Layout settled(Layout next, Box[] wanted, int first) {
        Box[] settled = Room.settle(wanted, first, taken, f);
        for (int i = 0; i < rest.length; i++) if (i != first && !settled[i].equals(rest[i])) next = next.with(shown.get(i).code, Place.of(settled[i], f, next.get(shown.get(i).code).percent()));
        return next;
    }

    void size(Element element, int way) {
        int at = shown.indexOf(element);
        if (at < 0 || held()) return;
        resize(element, sized(element, way));
    }

    private void resize(Element element, int percent) {
        int at = shown.indexOf(element);
        if (at < 0) return;
        chosen = element.code;
        Place old = hud.layout().get(element.code), next = old.sized(percent);
        if (next.equals(old)) return;
        rest[at] = next.box(f, element.wide, element.tall);
        hud.set(settled(hud.layout().with(element.code, next), rest, at));
    }

    int sized(Element element, int way) { return f.percent(Math.clamp(f.unit(hud.layout().get(element.code).percent()) + way, f.smallest(), f.dot() * 2)); }

    void show(Element element, boolean on) {
        hud.set(hud.layout().with(element.code, hud.layout().get(element.code).shown(on)));
        chosen = on ? element.code : chosen == element.code ? 0 : chosen;
    }

    void reset(Element element) {
        hud.set(hud.layout().with(element.code, hud.first(element.code).shown(true)));
        land();
        chosen = element.code;
    }

    void copy() { ui.copy(hud.layout().text()); }

    boolean paste() {
        String text = ui.paste();
        Layout read = Layout.read(text == null ? "" : text, hud.layout());
        if (read != null) hud.set(read);
        return read != null;
    }

    void settings(Element element) { outside.settings(element == null || element.settings.isEmpty() ? "HUD" : element.settings.getFirst().label); }
    void done() { outside.done(); }
    void choose(Element element) { chosen = element == null ? 0 : element.code; }
    Hud hud() { return hud; }
    Ui ui() { return ui; }
    Frame frame() { return f; }
    Grip grip(Element element) { return drags[hud.elements.indexOf(element)]; }
    List<Box> spots() { return List.of(spots); }
    List<Other> others() { return others; }
    List<Magnets.Guide> guides() { return guides; }
    Tools tools() { return tools; }
    boolean dragging() { return drag != null; }
    private boolean held() { return drag != null || handle; }
    Box dragged() { return drag == null ? null : spot(drag.element); }

    boolean inTheWay(Box box) { return box.hits(spots()) || others.stream().anyMatch(other -> other.box().hits(box)); }

    Place place(Element element) {
        Place place = hud.layout().get(element.code);
        return element == stretching ? place.sized(stretched) : place;
    }

    Element chosen() {
        for (Element element : shown) if (element.code == chosen) return element;
        return null;
    }

    Box spot(Element element) { return spots[shown.indexOf(element)]; }

    @Override
    public String title() { return "HUD"; }

    @Override
    public boolean stale() { return hud.changed() || tools.waits() && !landing() || hud.editing() && drag == null && !others.equals(outside.others()); }

    @Override
    public void shown() {
        hud.editing(true);
        chosen = 0;
        tools = new Tools(this);
    }

    @Override
    public void left() {
        ui.drop();
        tools.close();
        hud.editing(false);
        hud.save();
    }

    public void stop() {
        if (hud.editing()) left();
        hud.flush();
    }

    public List<Box> seen() { return hud.editing() || !drawn ? List.of() : List.copyOf(seen); }
    public boolean asleep(float now) { return !hud.changed() && !hud.editing() && !drawn && now > quiet; }

    @Override
    public boolean escape() { return tools.close(); }

    @Override
    public boolean takes(String text) {
        if (!hud.editing() || held() || text.length() != 1) return false;
        char key = text.charAt(0);
        if (key >= '1' && key < '1' + Hud.SLOTS) hud.slot(key - '1');
        else if (chosen() != null && (key == '+' || key == '=')) size(chosen(), 1);
        else if (chosen() != null && key == '-') size(chosen(), -1);
        else return false;
        return true;
    }

    @Override
    public boolean key(Key key) {
        if (!hud.editing() || held()) return held() && key != Key.ESCAPE;
        int step = ui.shifted() ? 10 : 1;
        Element element = tools.open() ? null : chosen();
        switch (key) {
            case UNDO, REDO -> {
                hud.step(key == Key.UNDO ? -1 : 1);
                land();
            }
            case MENU -> {
                if (!tools.close()) tools.menu(tools.edged() ? null : element, element == null ? null : spot(element));
            }
            case COPY -> copy();
            case PASTE -> paste();
            case LEFT, RIGHT, UP, DOWN -> {
                if (element == null) return false;
                commit(element, spot(element).to(spot(element).x() + (key == Key.LEFT ? -step : key == Key.RIGHT ? step : 0) * f.dot(), spot(element).y() + (key == Key.UP ? -step : key == Key.DOWN ? step : 0) * f.dot()).within(f));
            }
            case DELETE, BACKSPACE -> {
                if (element != null) show(element, false);
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private void lay() {
        Frame now = new Frame(ui.width(), ui.height(), ui.dot());
        if (hud.editing() || !now.equals(f) || scale != outside.scale()) taken = outside.taken();
        others = hud.editing() ? outside.others() : List.of();
        f = now;
        scale = outside.scale();
        shown.clear();
        for (Element element : hud.elements) if (hud.layout().get(element.code).shown() && (hud.editing() || element.waits() || !element.empty())) shown.add(element);
        Box[] wanted = new Box[shown.size()];
        for (int i = 0; i < wanted.length; i++) {
            Place place = place(shown.get(i));
            shown.get(i).size(ui.type(), place.across());
            wanted[i] = place.box(f, shown.get(i).wide, shown.get(i).tall);
        }
        spots = rest = Room.settle(wanted, -1, taken, f);
        guides = List.of();
        if (drag == null) return;
        Magnets.Pull pull = drag.pulled();
        int at = shown.indexOf(drag.element);
        if (at < 0) {
            at = shown.size();
            shown.add(drag.element);
            rest = Arrays.copyOf(rest, at + 1);
            rest[at] = pull.landing();
        }
        spots = rest.clone();
        spots[at] = pull.landing();
        guides = pull.guides();
    }

    @Override
    public Node build(Ui ui) {
        this.ui = ui;
        boolean editing = hud.editing();
        hud.seen();
        if (editing && ui.focus().startsWith("element ")) chosen = Integer.parseInt(ui.focus().substring(8));
        lay();
        Node root = Node.stack().size(ui.wide(), ui.high()).key("hud"), top = null;
        if (editing) ground(root);
        drawn = editing;
        List<Integer> here = new ArrayList<>(shown.size());
        seen.clear();
        for (int i = 0; i < shown.size(); i++) {
            Element element = shown.get(i);
            if (!editing && (element.empty() || hud.hides(element) || hud.covers(spots[i]))) continue;
            seen.add(spots[i]);
            if (!editing && hud.darkens(spots[i])) {
                dawns.put(element.code, Float.NaN);
                continue;
            }
            dawns.computeIfPresent(element.code, (code, until) -> until.isNaN() ? (Float) (ui.now() + Motion.length(Motion.OUT)) : until < ui.now() ? null : until);
            drawn = true;
            here.add(element.code);
            Node node = element(element, spots[i], editing);
            if (drag != null && drag.element == element) top = node;
            else root.with(node);
        }
        root.with(top);
        if (editing && drag == null && !tools.open() && chosen() != null) root.with(handle(chosen()));
        if (hud.alone() && !here.containsAll(before)) ui.quads.linger(before.stream().anyMatch(code -> !here.contains(code) && dawns.containsKey(code)) ? DUSK : Motion.length(Motion.IN));
        before.clear();
        before.addAll(here);
        if (!drawn) quiet = hud.alone() ? ui.now() + .3f : ui.now();
        if (!editing) return root;
        tools.add(root);
        return root;
    }

    private Box grid(Box box) {
        int x = f.down(box.x()), y = f.down(box.y());
        return new Box(x, y, f.up(box.right()) - x, f.up(box.bottom()) - y).within(f);
    }

    private Other under(Box box) {
        Other out = null;
        double most = .1;
        for (Other other : others) {
            Box o = other.box();
            double share = Math.max(0, Math.min(box.right(), o.right()) - Math.max(box.x(), o.x())) * (double) Math.max(0, Math.min(box.bottom(), o.bottom()) - Math.max(box.y(), o.y())) / Math.min((long) o.w() * o.h(), (long) box.w() * box.h());
            if (share <= most) continue;
            most = share;
            out = other;
        }
        return out;
    }

    private Node layer(String key, Consumer<Paint> paint) { return Node.stack().at(0, 0).size(ui.wide(), ui.high()).key(key).paint(paint); }

    private void ground(Node root) {
        Node game = layer("game", p -> {}).ringed().says("Your game", "HUD", "", "").act(() -> choose(null)).second(() -> tools.menu(null));
        root.with(game);
        if (ui.focus().equals("game")) ui.focusNext(ui.shifted() || shown.isEmpty() ? "tool Done" : "element " + shown.getFirst().code);
        if (drag == null) return;
        Other under = under(spot(drag.element));
        root.with(layer("under", p -> {
            lines(p);
            if (under != null) outline(p, "Another mod", grid(under.box()), .4);
        }));
    }

    private Node element(Element element, Box box, boolean editing) {
        Place place = place(element);
        int unit = f.unit(place.percent());
        Node node = Node.stack().key("element " + element.code).at(box.x() / f.dot(), box.y() / f.dot()).size((box.w() + f.dot() - 1) / f.dot(), (box.h() + f.dot() - 1) / f.dot())
            .pixels(box.x(), box.y(), unit).pace(!editing ? dawns.containsKey(element.code) ? Motion.OUT : element.pace() : landing() ? Motion.GLIDE : Motion.NONE, before.contains(element.code) && !dawns.containsKey(element.code), 0, 0).ringed();
        if (!editing) return node.paint(element::draw);
        return node.says(element.name, "HUD element", place.says(), "").grip(grip(element)).second(() -> tools.menu(element)).twice(() -> settings(element)).paint(p -> {
            element.draw(p);
            if (drag == null && (chosen == element.code || !tools.open() && ui.hovered(node))) outline(p, element.name, box, .85);
            if (drag == null && chosen == element.code && !tools.open()) corner(p, element, box);
        });
    }

    private Node handle(Element element) {
        Box box = spot(element);
        Place place = place(element);
        int dot = f.dot(), x = place.across() == 2 ? box.x() - 2 * dot : box.right() + 2 * dot, y = place.down() == 2 ? box.y() - 2 * dot : box.bottom() + 2 * dot, half = HANDLE * dot / 2;
        Node node = Node.stack().key("handle").at(Math.clamp(f.near(x - half) / dot, 0, ui.wide() - HANDLE), Math.clamp(f.near(y - half) / dot, 0, ui.high() - HANDLE)).size(HANDLE, HANDLE)
            .says(element.name + ", size", "Handle", place.percent() + "%", "Drag to resize").ringed().grip(stretches[hud.elements.indexOf(element)]);
        if (!this.handle && ui.focus().equals("handle")) ui.focusNext(ui.shifted() ? "element " + element.code : "tool Smaller");
        return node;
    }

    private void corner(Paint p, Element element, Box box) {
        Place place = place(element);
        int dot = f.dot(), x = place.across() == 2 ? box.x() - 3 * dot : box.right(), y = place.down() == 2 ? box.y() - 3 * dot : box.bottom();
        p.pixels(x - dot, y - dot, 5 * dot, 5 * dot).fill(p.theme.night);
        p.pixels(x, y, 3 * dot, 3 * dot).fill(Theme.WHITE);
    }

    private void outline(Paint p, String name, Box box, double strength) {
        int dot = f.dot();
        p.part(90_000);
        frame(p, box, dot, alpha(p.theme.night, strength));
        frame(p, box, 2 * dot, alpha(Theme.WHITE, strength));
        tools.name(name, box, strength);
    }

    private void frame(Paint p, Box box, int out, int color) {
        int line = f.dot();
        p.pixels(box.x() - out, box.y() - out, box.w() + 2 * out, line).fill(color);
        p.pixels(box.x() - out, box.bottom() + out - line, box.w() + 2 * out, line).fill(color);
        p.pixels(box.x() - out, box.y() - out + line, line, box.h() + 2 * (out - line)).fill(color);
        p.pixels(box.right() + out - line, box.y() - out + line, line, box.h() + 2 * (out - line)).fill(color);
    }

    private void lines(Paint p) {
        int line = f.dot();
        for (Magnets.Guide guide : guides) {
            boolean up = guide.upright();
            int from = Math.max(0, guide.from()), to = Math.min(up ? f.h() : f.w(), guide.to()), at = Math.min(f.down(guide.at()), f.down((up ? f.w() : f.h()) - line)), beside = at < line ? at + line : at - line;
            p.part(up ? 1 : 2);
            (up ? p.pixels(beside, from, line, to - from) : p.pixels(from, beside, to - from, line)).fill(p.theme.night);
            (up ? p.pixels(at, from, line, to - from) : p.pixels(from, at, to - from, line)).fill(Theme.WHITE);
        }
    }
}
