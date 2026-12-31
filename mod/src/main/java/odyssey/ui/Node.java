package odyssey.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.IntConsumer;

public final class Node {
    private static final int ROW = 0, COLUMN = 1, STACK = 2, TILES = 3;
    static final int LINE = 10, RAIL = 6;
    final List<Node> kids = new ArrayList<>();
    final int[] at = new int[2], size = new int[2];
    private final int flow;
    private final int[] fit = new int[2], fixed = {-1, -1}, grow = new int[2], pad = new int[2], place = {-1, -1};
    private int gap, least, breaks, tallest = Integer.MAX_VALUE;
    private String text;
    private boolean bold, wraps;
    private List<String> words = List.of();
    int scale = 1, color, lines, align;
    Consumer<Paint> paint, under;
    Node parent, twin, from;
    boolean scrolls, yields, fades, modal, busy, ringed, bare, beside;
    String key, label, role = "", value = "", help = "", lock, tip;
    long id;
    Runnable act, second;
    Hue hue = Hue.MAIN;
    int cell, across, columns, cells, rail = 3;
    IntConsumer step;
    DoubleConsumer drag;
    IntConsumer roll;
    Pull pull;
    Edit edit;
    Grip grip;
    Runnable twice;
    int left, top, unit, pace = -1, pushX, pushY;
    boolean known;

    private Node(int flow) { this.flow = flow; }

    public static Node row(Node... kids) { return new Node(ROW).with(kids); }
    public static Node column(Node... kids) { return new Node(COLUMN).with(kids); }
    public static Node stack(Node... kids) { return new Node(STACK).with(kids); }
    public static Node tiles(int least, Node... kids) {
        Node node = new Node(TILES);
        node.least = least;
        return node.with(kids);
    }
    public static Node space() { return new Node(STACK).grow(1); }
    public static Node text(String text, int color) {
        Node node = new Node(STACK);
        node.text = text;
        node.color = color;
        return node;
    }

    public static Node words(String text, int color) {
        Node node = text(text, color);
        node.wraps = true;
        return node;
    }

    public Node with(Node... more) {
        for (Node kid : more) if (kid != null) kids.add(kid);
        return this;
    }

    public Node at(int x, int y) { place[0] = x; place[1] = y; return this; }
    public Node size(int w, int h) { return width(w).height(h); }
    public Node width(int w) { fixed[0] = w; return this; }
    public Node height(int h) { fixed[1] = h; return this; }
    public Node grow(int share) { grow[0] = grow[1] = share; return this; }
    public Node fill() { grow[0] = 1; return this; }
    public Node tall(int most) { grow[1] = 1; tallest = most; return this; }
    public Node pad(int x, int y) { pad[0] = x; pad[1] = y; return this; }
    public Node gap(int dots) { gap = dots; return this; }
    public Node center() { align = 1; return this; }
    public Node scale(int most) { scale = most; return this; }
    public Node bold() { bold = true; return this; }
    public Node scroll() { scrolls = true; return this; }
    public Node yields() { yields = true; return this; }
    public Node fades() { fades = true; return this; }
    public Node modal() { modal = true; return this; }
    public Node key(String key) { this.key = key; return this; }
    public Node paint(Consumer<Paint> paint) { this.paint = paint; return this; }
    public Node under(Consumer<Paint> under) { this.under = under; return this; }
    public Node says(String label, String role, String value, String help) {
        this.label = label;
        this.role = role;
        this.value = value;
        this.help = help;
        return this;
    }
    public Node act(Runnable act) { this.act = act; return this; }
    public Node second(Runnable second) { this.second = second; return this; }
    public Node grid(int cell, int columns, int cells) {
        this.cell = across = cell;
        this.columns = columns;
        this.cells = cells;
        scrolls = true;
        return this;
    }
    public Node cells(int cell, int cells) { return grid(cell, 0, cells).grow(1); }
    public int columns() { return Math.max(1, columns); }
    public Node across(int dots) { across = dots; return this; }
    public Node rail(int dots) { rail = dots; return this; }
    public Node step(IntConsumer step) { this.step = step; return this; }
    public Node drag(DoubleConsumer drag) { this.drag = drag; return this; }
    public Node roll(IntConsumer roll) { this.roll = roll; label = label == null ? "Details" : label; return this; }
    public Node ringed() { ringed = true; return this; }
    public Node pull(Pull pull) { this.pull = pull; return this; }
    public Node grip(Grip grip) { this.grip = grip; return this; }
    public Node twice(Runnable twice) { this.twice = twice; return this; }
    public Node pixels(int left, int top, int unit) {
        this.left = left;
        this.top = top;
        this.unit = unit;
        return this;
    }
    public Node pace(int curve, boolean known, int pushX, int pushY) {
        pace = curve;
        this.known = known;
        this.pushX = pushX;
        this.pushY = pushY;
        return this;
    }
    public Node hue(Hue hue) { this.hue = hue; return this; }
    public Node tip(String name) { tip = name; return this; }
    public Node beside() { beside = true; return this; }
    public Node lock(String reason) { lock = reason; return this; }
    public Node busy() { busy = true; lock = "Working"; return this; }

    public Node twin(Node control) { twin = control; return this; }
    public Node drops(Node control) { from = control; return this; }

    public List<Node> kids() { return List.copyOf(kids); }
    public boolean isEmpty() { return kids.isEmpty(); }
    public int wide() { return fixed[0]; }
    public int high() { return fixed[1]; }
    public int left() { return at[0]; }
    public int top() { return at[1]; }
    public int width() { return size[0]; }
    public int height() { return size[1]; }
    String text() { return text; }
    List<String> words() { return words; }
    int least(Type type) {
        measure(type, 0);
        return fit[0];
    }
    boolean fills() { return grow[0] > 0; }
    boolean isBold() { return bold; }
    String told() {
        StringBuilder out = new StringBuilder(text == null ? "" : text);
        for (Node kid : kids) out.append(kid.told()).append('|');
        return out.toString();
    }
    boolean active() { return label != null || twin != null; }

    void layout(Type type, int x, int y, int w, int h) {
        measure(type, 0);
        arrange(0, x, w);
        measure(type, 1);
        arrange(1, y, h);
    }

    private static List<String> wrap(Type type, String text, boolean bold, int room) {
        List<String> out = new ArrayList<>();
        String line = "";
        for (String word : text.split(" ")) {
            String longer = line.isEmpty() ? word : line + " " + word;
            if (!line.isEmpty() && type.width(longer, bold) > room) {
                out.add(line);
                longer = word;
            }
            line = longer;
        }
        out.add(line);
        return out;
    }

    private int row(int at) {
        int tall = 0;
        for (int i = at - at % breaks; i < Math.min(kids.size(), at - at % breaks + breaks); i++) tall = Math.max(tall, kids.get(i).fit[1]);
        return tall;
    }

    private void measure(Type type, int axis) {
        int main = 0, cross = 0;
        for (Node kid : kids) {
            kid.measure(type, axis);
            int reach = kid.fit[axis] + Math.max(0, kid.place[axis]);
            cross = Math.max(cross, reach);
            if (kid.place[axis] < 0) main += kid.fit[axis] + gap;
        }
        if (flow == TILES) {
            cross = axis == 0 ? least : -gap;
            for (int i = 0; axis == 1 && i < kids.size(); i += breaks) cross += row(i) + gap;
        }
        if (text != null) {
            int wide = Math.max(1, type.width(text, bold) - 1);
            if (axis == 1) {
                scale = wraps ? 1 : Math.clamp(size[0] / wide, 1, scale);
                words = wraps ? wrap(type, text, bold, size[0] + 1) : List.of(text);
            }
            cross = scale * (axis == 0 ? wide : words.size() * LINE - 3);
        }
        fit[axis] = fixed[axis] >= 0 ? fixed[axis] : (flow == axis ? Math.max(cross, main - gap) : cross) + 2 * pad[axis];
    }

    private void shrink(int room) {
        if (text == null || scale == 1 || fixed[0] >= 0) return;
        int one = fit[0] / scale;
        scale = Math.clamp(room / one, 1, scale);
        fit[0] = one * scale;
    }

    private void arrange(int axis, int start, int room) {
        if (cell > 0 && grow[0] > 0) {
            if (axis == 0) columns = Math.max(1, (room - RAIL) / across);
            else room -= room % cell;
        }
        at[axis] = start;
        size[axis] = room;
        int inside = room - 2 * pad[axis], free = inside + gap, shares = 0, soft = 0, next = start + pad[axis];
        if (flow == TILES) {
            tile(axis, next, inside);
            return;
        }
        if (flow == axis) for (Node kid : kids) {
            free -= kid.fit[axis] + gap;
            shares += kid.grow[axis];
            if (kid.yields) soft += kid.fit[axis];
        }
        for (Node kid : kids) {
            if (kid.place[axis] >= 0) {
                kid.arrange(axis, start + kid.place[axis], kid.grow[axis] > 0 ? inside - kid.place[axis] : kid.fit[axis]);
            } else if (flow != axis) {
                if (axis == 0) kid.shrink(inside);
                int taken = kid.grow[axis] > 0 ? axis == 0 ? inside : Math.min(inside, kid.tallest) : axis == 1 && !kid.scrolls ? kid.fit[axis] : Math.min(kid.fit[axis], inside);
                kid.arrange(axis, next + (inside - taken) * align / 2, taken);
            } else {
                int extra = 0;
                if (free > 0 && kid.grow[axis] > 0) {
                    extra = free * kid.grow[axis] / shares;
                    free -= extra;
                    shares -= kid.grow[axis];
                } else if (free < 0 && !scrolls && kid.yields && soft > 0) {
                    extra = Math.max(Math.floorDiv(free * kid.fit[axis], soft), -kid.fit[axis]);
                    free -= extra;
                    soft -= kid.fit[axis];
                } else if (free < 0 && !scrolls && (kid.grow[axis] > 0 || axis == 0 && kid.text != null)) {
                    extra = Math.max(free, -kid.fit[axis]);
                    free -= extra;
                }
                kid.arrange(axis, next, kid.fit[axis] + extra);
                next += kid.size[axis] + gap;
            }
        }
        if (axis == 1) lines = cell > 0 ? (cells + columns - 1) / columns * cell : next - gap - start + pad[axis];
    }

    private void tile(int axis, int start, int inside) {
        if (axis == 0) breaks = Math.max(1, (inside + gap) / (least + gap));
        int wide = (inside + gap) / breaks - gap, next = start;
        for (int i = 0; i < kids.size(); i++) {
            int column = i % breaks;
            if (axis == 0) kids.get(i).arrange(0, start + (breaks == 1 ? 0 : column * (inside - wide) / (breaks - 1)), wide);
            else {
                kids.get(i).arrange(1, next, row(i));
                if (column == breaks - 1) next += row(i) + gap;
            }
        }
        if (axis == 1) lines = size[1];
    }
}
