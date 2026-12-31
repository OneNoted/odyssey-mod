package odyssey.ui;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class Audit {
    private record Area(int x, int y, int right, int bottom) {
        boolean meets(Area other, int by) { return Math.min(right, other.right) - Math.max(x, other.x) > by && Math.min(bottom, other.bottom) - Math.max(y, other.y) > by; }
        boolean holds(Area other, int by) { return other.x >= x - by && other.y >= y - by && other.right <= right + by && other.bottom <= bottom + by; }
        Area cut(Area other) { return new Area(Math.max(x, other.x), Math.max(y, other.y), Math.min(right, other.right), Math.min(bottom, other.bottom)); }
        @Override
        public String toString() { return x + "," + y + " " + (right - x) + "x" + (bottom - y); }
    }

    private record Run(Area at, Area clip, int first, int last, boolean scrolls) {}
    private record Control(Node node, Area at, boolean scrolls) {}

    private static final Set<String> PASSED = Set.of("HUD", "Handle");
    private static final Set<String> SURFACES = Set.of("HUD", "Map", "Panel", "Grid", "Model", "Picture", "");
    private static final int SOLID = 200, PICTURE = 40;
    private final Ui ui;
    private final Runnable settle;
    private final Set<String> found = new LinkedHashSet<>();

    public Audit(Ui ui, Runnable settle) {
        this.ui = ui;
        this.settle = settle;
    }

    public List<String> look() {
        settle.run();
        found.clear();
        int dot = ui.dot();
        Area screen = new Area(0, 0, ui.wide() * dot, ui.high() * dot), window = area(ui.window(), dot);
        if (!screen.holds(window, 0)) found.add("the window sticks out of the screen: " + dots(window, dot) + " on " + ui.wide() + "x" + ui.high());
        List<Control> controls = controls(dot);
        for (Control one : controls) if (!one.scrolls && !window.holds(one.at, 0)) found.add(name(one) + " sticks out of its window: " + dots(one.at, dot) + " in " + dots(window, dot));
        for (Control one : controls) if (one.node.role.equals("Text field") && one.node.size[0] < 50) found.add(name(one) + " leaves only " + one.node.size[0] + " dots to type in");
        for (int i = 0; i < controls.size(); i++) for (int j = i + 1; j < controls.size(); j++) apart(controls.get(i), controls.get(j), dot);
        for (int i = 0; i < ui.quads.count(); i++) {
            int kind = ui.quads.flags(i) & 7, unit = ui.quads.unit(i, dot);
            Area at = quad(i);
            if (!ui.quads.visible(i) || kind != Quads.BOX && kind != Quads.ICON) continue;
            if (unit % dot != 0) found.add("a shape is drawn in dots of " + unit + " pixels instead of " + dot + " at " + dots(at, dot));
            else if (at.x % dot != 0 || at.y % dot != 0 || at.right % dot != 0 || at.bottom % dot != 0) found.add("a shape sits between two dots at " + at);
        }
        List<Run> runs = runs(dot);
        for (Run run : runs) {
            if (run.at.x < run.clip.x - dot || run.at.right > run.clip.right + dot) found.add("text is cut at the side without … at " + dots(run.at, dot));
            else if (!run.scrolls && !screen.holds(run.at, dot)) found.add("text sticks out of the screen at " + dots(run.at, dot));
            else if (!controls.isEmpty() && !run.scrolls && !window.holds(run.at, dot) && screen.holds(window, 0)) found.add("text sticks out of its window at " + dots(run.at, dot));
            for (Control one : controls) {
                if (SURFACES.contains(one.node.role) || one.scrolls != run.scrolls) continue;
                int middle = (run.at.y + run.at.bottom) / 2, end = end(run);
                if (middle > one.at.y && middle < one.at.bottom && run.at.x >= one.at.x && run.at.x < one.at.right && end > one.at.right + dot) found.add("text runs out of " + name(one) + " by " + (end - one.at.right) / dot + " dots");
            }
        }
        for (int i = 0; i < runs.size(); i++) for (int j = i + 1; j < runs.size(); j++) {
            Run low = runs.get(i), high = runs.get(j);
            if (low.at.cut(low.clip).meets(high.at.cut(high.clip), 2 * dot) && !covered(low, high) && !shade(low.at, high.at, dot)) found.add("texts overlap at " + dots(low.at.cut(high.at), dot));
        }
        return List.copyOf(found);
    }

    public List<String> faint() {
        settle.run();
        found.clear();
        int dot = ui.dot();
        Quads q = ui.quads;
        List<Control> controls = controls(dot);
        List<Run> runs = runs(dot);
        for (Run run : runs) if (run.first < q.count() && (q.flags(run.first) & 1 << 13) == 0 && runs.stream().noneMatch(one -> shade(run.at, one.at, dot))) read(controls, "text", run.at, q.color(run.first, 0), run.first, false, 4.5, dot);
        for (int i = 0; i < q.count(); i++) if (q.visible(i) && (q.flags(i) & 7) == Quads.ICON && q.color(i, 0) >>> 24 > 0 && shown(i) && !shadow(i, dot) && !edge(i)) read(controls, "an icon", quad(i), q.color(i, 0), i, ui.plain(), 3, dot);
        for (Paint.Label label : ui.labels()) {
            int y = label.y() + ui.scrolled(label.factor());
            if (y + 7 * dot < label.clip0() >>> 16 || y > label.clip1() >>> 16) continue;
            if (ui.labels().stream().anyMatch(one -> one.text().equals(label.text()) && one.x() < label.x() && label.x() - one.x() <= 2 * dot && label.x() - one.x() == label.y() - one.y())) continue;
            read(controls, '"' + label.text() + '"', new Area(label.x(), y, label.x() + Math.min(12 * dot, ui.type().width(label.text(), label.bold()) * label.scale()), y + 7 * dot), label.color(), q.count(), true, 4.5, dot);
        }
        return List.copyOf(found);
    }

    private boolean edge(int i) {
        for (int j = 0; j < ui.quads.count(); j++) if ((ui.quads.flags(j) & 7) == Quads.ICON && quad(i).equals(quad(j)) && Color.contrast(ui.quads.color(j, 0), 0xFF000000) > Color.contrast(ui.quads.color(i, 0), 0xFF000000)) return true;
        return false;
    }

    private boolean shadow(int i, int dot) {
        for (int j = i + 1; j < ui.quads.count(); j++) if ((ui.quads.flags(j) & 7) == Quads.ICON && ui.quads.color(j, 1) == ui.quads.color(i, 1) && shade(quad(i), quad(j), dot)) return true;
        return false;
    }

    private boolean shown(int i) {
        Area at = quad(i);
        int x = (at.x + at.right) / 2, y = (at.y + at.bottom) / 2;
        return x >= ui.quads.clip(i, 0) && y >= ui.quads.clip(i, 1) && x < ui.quads.clip(i, 2) && y < ui.quads.clip(i, 3);
    }

    private void read(List<Control> controls, String what, Area at, int color, int last, boolean plain, double least, int dot) {
        int x = (at.x + at.right) / 2, y = (at.y + at.bottom) / 2;
        for (Control one : controls) if (one.node.lock != null && x >= one.at.x - 16 * dot && x < one.at.right && y >= one.at.y && y < one.at.bottom) return;
        int under = 0xFF000000;
        double open = 1;
        for (int i = 0; i < last; i++) {
            Area box = quad(i);
            int kind = ui.quads.flags(i) & 7, flags = ui.quads.flags(i);
            if (!ui.quads.visible(i) || x < box.x || x >= box.right || y < box.y || y >= box.bottom || x < ui.quads.clip(i, 0) || y < ui.quads.clip(i, 1) || x >= ui.quads.clip(i, 2) || y >= ui.quads.clip(i, 3)) continue;
            if (kind == Quads.TILE || kind == Quads.CHART || kind == Quads.GLYPH && box.right - box.x > 24 * dot) return;
            if (kind != Quads.BOX && kind != Quads.BACK || (flags & 1 << 28) != 0) continue;
            double u = kind == Quads.BACK || plain ? 0 : (flags & 1 << 16) != 0 ? (x - box.x) / (double) (box.right - box.x) : (y - box.y) / (double) (box.bottom - box.y);
            int fill = u == 0 ? ui.quads.color(i, 0) : Color.mix(ui.quads.color(i, 0), ui.quads.color(i, 1), u);
            double alpha = (fill >>> 24) / 255.0 * (plain || (flags & 1 << 14) == 0 ? 1 : Math.sin(Math.PI * (x - box.x) / (box.right - box.x)));
            under = Color.mix(under, fill | 0xFF000000, alpha);
            open *= kind == Quads.BACK ? 0 : 1 - alpha;
        }
        if (open > .4) return;
        double got = Color.contrast(Color.mix(under, color | 0xFF000000, (color >>> 24) / 255.0), under);
        if (got < least) found.add("%s can hardly be read, its contrast is %.1f: #%06X on #%06X at %s".formatted(what, got, color & 0xFFFFFF, under & 0xFFFFFF, dots(at, dot)));
    }

    private static boolean shade(Area low, Area high, int dot) {
        int across = low.x - high.x;
        return across > 0 && across <= 2 * dot && across == low.y - high.y && across == low.right - high.right;
    }

    public boolean has(String key) { return controls(ui.dot()).stream().anyMatch(one -> key.equals(one.node.key)); }

    public int rest(int row) {
        int dot = ui.dot();
        for (Control one : controls(dot)) {
            Node grid = one.node;
            if (grid.cell == 0 || grid.cells == 0) continue;
            int cell = Math.min(row * grid.columns, grid.cells - 1);
            ui.point(one.at.x + (cell % grid.columns + .5) * grid.across * dot, one.at.y + (cell / grid.columns + .5) * grid.cell * dot);
            settle.run();
            return cell;
        }
        return -1;
    }

    public String said() { return controls(ui.dot()).stream().filter(one -> one.node.cell > 0).map(one -> one.node.value).findFirst().orElse(""); }

    public boolean rest(String key) {
        for (Control one : controls(ui.dot())) if (key.equals(one.node.key)) {
            ui.point((one.at.x + one.at.right) / 2.0, (one.at.y + one.at.bottom) / 2.0);
            settle.run();
            return true;
        }
        return false;
    }

    public String name(String key) { return controls(ui.dot()).stream().filter(one -> key.equals(one.node.key)).map(one -> one.node.label).findFirst().orElse(""); }

    public String list() {
        for (Control one : controls(ui.dot())) if (one.node.cell > 0) return one.node.key.equals("people") ? said() : said() + "\n" + quads(one.at);
        return "";
    }

    public String picture() {
        StringBuilder out = new StringBuilder();
        for (Control one : controls(ui.dot())) out.append(name(one)).append('\n');
        out.append(quads(new Area(0, 0, ui.width(), ui.height())));
        for (Paint.Item item : ui.items()) out.append(item.icon()).append(' ').append(item.x()).append(' ').append(item.y()).append('\n');
        return out.toString();
    }

    private String quads(Area within) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < ui.quads.count(); i++) {
            if (!ui.quads.visible(i) || !within.meets(quad(i), 0)) continue;
            out.append(ui.quads.flags(i) & 7).append(' ').append(quad(i));
            for (int slot = 0; slot < 4; slot++) out.append(' ').append(Integer.toHexString(ui.quads.color(i, slot)));
            out.append('\n');
        }
        return out.toString();
    }

    private void apart(Control one, Control two, int dot) {
        if (one.scrolls != two.scrolls || !one.at.meets(two.at, dot) || kin(one.node, two.node) || kin(two.node, one.node)) return;
        if (SURFACES.contains(one.node.role) || one.node.twin != null || two.node.twin != null) return;
        found.add(name(one) + " and " + name(two) + " overlap at " + dots(one.at.cut(two.at), dot));
    }

    private static boolean kin(Node above, Node node) {
        for (Node at = node; at != null; at = at.parent) if (at == above) return true;
        return above.twin == node;
    }

    private boolean covered(Run low, Run high) {
        Area shared = low.at.cut(high.at);
        for (int i = low.last + 1; i < high.first; i++) {
            int kind = ui.quads.flags(i) & 7;
            if (!ui.quads.visible(i) || kind != Quads.BOX && kind != Quads.BACK) continue;
            if (kind == Quads.BOX && (ui.quads.color(i, 0) >>> 24 < SOLID || ui.quads.color(i, 1) >>> 24 < SOLID)) continue;
            if (quad(i).holds(shared, 0)) return true;
        }
        return false;
    }

    private int end(Run run) {
        if (run.last >= ui.quads.count()) return run.at.right;
        Area last = quad(run.last);
        return last.x + (last.right - last.x) / 4;
    }

    private Area quad(int i) {
        int down = ui.scrolled(ui.quads.factor(i)), x = ui.quads.left(i), y = ui.quads.top(i) + down;
        return new Area(x, y, x + ui.quads.width(i), y + ui.quads.height(i));
    }

    private boolean outline(int i) {
        if (!ui.quads.outlined(i) || ui.quads.color(i, 0) != 0xFF000000) return false;
        for (int j = i + 1; j < ui.quads.count(); j++) if ((ui.quads.flags(j) & 7) == Quads.GLYPH && ui.quads.color(j, 0) != 0xFF000000 && quad(j).equals(quad(i))) return true;
        return false;
    }

    private List<Run> runs(int dot) {
        List<Run> out = new ArrayList<>();
        List<Area> tabs = controls(dot).stream().filter(one -> one.node.role.equals("Tab")).map(Control::at).toList();
        int color = 0;
        Run run = null;
        for (int i = 0; i < ui.quads.count(); i++) {
            if ((ui.quads.flags(i) & 7) != Quads.GLYPH || (ui.quads.flags(i) & Quads.FACE) != 0 || !ui.quads.visible(i) || ui.quads.color(i, 0) >>> 24 == 0) continue;
            Area at = quad(i), clip = new Area(ui.quads.clip(i, 0), ui.quads.clip(i, 1), ui.quads.clip(i, 2), ui.quads.clip(i, 3));
            if (at.bottom - at.y > PICTURE * dot || (ui.quads.flags(i) >> 8 & 15) == Quads.SHELF || outline(i)) continue;
            boolean scrolls = ui.quads.factor(i) != 0;
            if (scrolls && !clip.meets(at, 0)) continue;
            boolean joins = run != null && run.last == i - 1 && (color == ui.quads.color(i, 0) || at.x - run.at.right < dot && at.y == quad(i - 1).y) && at.x >= run.at.x && at.x - run.at.right < 9 * dot && Math.abs(at.y - run.at.y) < 5 * dot;
            int from = run == null ? 0 : run.at.x;
            joins &= tabs.stream().noneMatch(tab -> tab.x > from && tab.x <= at.x && tab.y <= at.y && tab.bottom >= at.bottom);
            if (joins) out.removeLast();
            run = joins ? new Run(new Area(run.at.x, Math.min(run.at.y, at.y), Math.max(run.at.right, at.right), Math.max(run.at.bottom, at.bottom)), clip, run.first, i, scrolls) : new Run(at, clip, i, i, scrolls);
            color = ui.quads.color(i, 0);
            out.add(run);
        }
        for (Paint.Label label : ui.labels()) {
            int wide = ui.type().width(label.text(), label.bold()) * label.scale(), y = label.y() + ui.scrolled(label.factor());
            Area clip = new Area(label.clip0() & 0xFFFF, label.clip0() >>> 16, label.clip1() & 0xFFFF, label.clip1() >>> 16), at = new Area(label.x(), y, label.x() + wide, y + 8 * label.scale());
            if (label.factor() == 0 || clip.meets(at, 0)) out.add(new Run(at, clip, ui.quads.count(), ui.quads.count(), label.factor() != 0));
        }
        return out;
    }

    public List<String> tab() {
        found.clear();
        settle.run();
        Map<Long, Node> wanted = new LinkedHashMap<>();
        for (Node node : stops()) if (!PASSED.contains(node.role)) wanted.put(node.id, node);
        if (wanted.isEmpty()) return List.of();
        Set<Long> reached = new LinkedHashSet<>();
        for (int i = 0; i < Math.max(wanted.size(), stops().size()) + 3; i++) {
            ui.key(Key.TAB, false, false);
            settle.run();
            Node here = focused();
            if (here == null) {
                found.add("after Tab nothing has the focus");
                continue;
            }
            if (reached.add(here.id) && !PASSED.contains(here.role)) visible(here);
        }
        for (Map.Entry<Long, Node> one : wanted.entrySet()) if (!reached.contains(one.getKey())) found.add("Tab never reaches " + name(one.getValue()));
        return List.copyOf(found);
    }

    private void visible(Node node) {
        int dot = ui.dot();
        Area screen = new Area(0, 0, ui.wide() * dot, ui.high() * dot), at = area(node, dot);
        for (Control one : controls(dot)) if (one.node.id == node.id) at = one.at;
        if (!screen.meets(at, 0)) {
            found.add("the focus on " + name(node) + " is outside the screen");
            return;
        }
        if (node.edit != null) return;
        Area near = new Area(at.x - 4 * dot, at.y - 4 * dot, at.right + 4 * dot, at.bottom + 4 * dot);
        int sides = 0;
        for (int i = 0; i < ui.quads.count(); i++) {
            if ((ui.quads.flags(i) & 7) != Quads.BOX || !ui.quads.visible(i)) continue;
            Area ring = quad(i);
            if (!near.holds(ring, 0) || !screen.holds(ring, 3 * dot)) continue;
            if (ui.quads.color(i, 2) == Theme.WHITE) return;
            if ((ui.quads.color(i, 0) & 0xFFFFFF) == 0xFFFFFF && ui.quads.color(i, 0) >>> 24 > 200 && (ring.right - ring.x == dot && ring.bottom - ring.y >= at.bottom - at.y || ring.bottom - ring.y == dot && ring.right - ring.x >= at.right - at.x)) sides++;
        }
        if (sides == 4) return;
        found.add("the focus on " + name(node) + " can't be seen");
    }

    private List<Control> controls(int dot) {
        List<Control> out = new ArrayList<>();
        for (Object spot : (List<?>) read("spots")) {
            Node node = (Node) part(spot, "node");
            boolean scrolls = (Boolean) part(spot, "scrolls");
            int down = scrolls ? Math.round(ui.scrolling() * dot) : 0;
            Area at = area(node, dot);
            out.add(new Control(node, new Area(at.x, at.y - down, at.right, at.bottom - down), scrolls));
        }
        return out;
    }

    private Node focused() {
        long focus = (Long) read("focus");
        for (Control one : controls(ui.dot())) if (one.node.id == focus) return one.node;
        return null;
    }

    @SuppressWarnings("unchecked")
    private List<Node> stops() {
        try {
            Method method = Ui.class.getDeclaredMethod("stops");
            method.setAccessible(true);
            return (List<Node>) method.invoke(ui);
        } catch (ReflectiveOperationException changed) {
            throw new IllegalStateException(changed);
        }
    }

    private Object read(String name) {
        try {
            Field field = Ui.class.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(ui);
        } catch (ReflectiveOperationException changed) {
            throw new IllegalStateException(changed);
        }
    }

    private static Object part(Object spot, String name) {
        try {
            for (RecordComponent one : spot.getClass().getRecordComponents()) if (one.getName().equals(name)) {
                one.getAccessor().setAccessible(true);
                return one.getAccessor().invoke(spot);
            }
        } catch (ReflectiveOperationException changed) {
            throw new IllegalStateException(changed);
        }
        throw new IllegalStateException(name);
    }

    private static Area area(Node node, int dot) { return new Area(node.at[0] * dot, node.at[1] * dot, (node.at[0] + node.size[0]) * dot, (node.at[1] + node.size[1]) * dot); }
    private static Area dots(Area at, int dot) { return new Area(at.x / dot, at.y / dot, at.right / dot, at.bottom / dot); }
    private static String name(Control one) { return name(one.node); }
    private static String name(Node node) { return node.role.isEmpty() ? "\"" + node.key + "\"" : node.role + " \"" + node.label + "\""; }
}
