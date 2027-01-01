package odyssey.ui;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

public final class Ui {
    public interface View {
        String title();

        Node build(Ui ui);

        default boolean escape() { return false; }

        default String typing() { return ""; }

        default boolean key(Key key) { return false; }

        default boolean stale() { return false; }

        default boolean takes(String text) { return false; }

        default void shown() {}

        default void left() {}
    }

    private record Spot(Node node, int left, int top, int right, int bottom, boolean scrolls) {}

    private static final int AHEAD = 400;
    private static final float NEVER = 1e9f;
    private static final int LEAVING = 100, ROW = 24;
    private static final String CRAMPED = "Make the window larger";
    public final Quads quads = new Quads();
    private final ByteBuffer frame = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder());
    private final Host host;
    private final List<Spot> spots = new ArrayList<>();
    private Map<String, Supplier<View>> tabs = Map.of();
    private int cell = -1;
    private boolean second;
    private Theme theme;
    private View view;
    private Paint paint;
    private Node scroller, held, window, trail;
    private int width, height, dot;
    private double pointerX = -1, pointerY = -1, pulled;
    private boolean parked;
    private final Patience patience = new Patience();
    private long hover, focus, press, refused;
    private String refusal = "";
    private int nudges;
    private String[] wanted = {};
    private double grabX, grabY;
    private boolean living, dirty, fresh, keyboard, still, plain, closing, turning, calm, shift, cramped, turned, covered;
    private float now, opened, closed, risen, fallen, scrollFrom, scrollSpeed, scrollStart;
    private int scroll, reach, base, near, far;
    private double rolled;

    public Ui(Host host, Theme theme) {
        this.host = host;
        this.theme = theme;
    }

    public void theme(Theme theme) {
        this.theme = theme;
        dirty = true;
    }

    public void open(View view, float now) {
        boolean back = closing && now >= closed && !gone(now);
        fallen = back ? (now - closed) * 1000 : NEVER;
        this.view = view;
        this.now = opened = now;
        closing = turning = false;
        dirty = fresh = true;
        hover = focus = press = 0;
        keyboard = false;
        jump(0);
        held = null;
        if (!back) quads.forget();
    }

    public void covered(boolean covered) { this.covered = covered; }
    public void calm() { calm = true; }
    public int dot() { return dot; }
    public boolean plain() { return plain; }
    public int width() { return width; }
    public int height() { return height; }
    public double pointerX() { return pointerX / dot; }
    public double pointerY() { return pointerY / dot; }
    public boolean shifted() { return shift; }
    public void shift(boolean held) {
        dirty |= shift != held && this.held != null;
        shift = held;
    }
    public int wide() { return width / dot; }
    public int high() { return height / dot; }
    public boolean roomy() { return wide() >= 560 && high() >= 330; }
    public void tabs(Map<String, Supplier<View>> tabs) { this.tabs = tabs; }
    public Map<String, Supplier<View>> tabs() { return tabs; }
    public View view() { return view; }

    public void show(String tab) {
        if (!tab.equals(view.title())) turn(tabs().get(tab).get());
    }

    public void turn(View next) {
        view = next;
        opened = now;
        dirty = turning = turned = true;
        focus = hover = press = 0;
        jump(0);
        cell = -1;
    }

    public int cell() { return parked ? -1 : cell; }
    public int choice(int chosen) { return chosen < 0 || cell() < 0 ? chosen : cell(); }

    public int[] rows(Node node) {
        float near = Math.min(scroll(), scroll), far = Math.max(scroll(), scroll) + node.size[1];
        return new int[] {(int) near / node.cell, Math.min((node.cells + node.columns - 1) / node.columns, (int) Math.ceil(far / node.cell))};
    }

    public void park() { parked = true; }

    public void reveal(Node node, int index) {
        park();
        int top = index / node.columns * node.cell;
        glide(Math.min(Math.max(scroll, top + node.cell - node.size[1]), top));
    }

    public void home() {
        quads.slide(Math.round((scroll() - base) * dot));
        jump(0);
        dirty = true;
    }

    public void jump(int to) {
        scroll = base = to;
        scrollFrom = scrollSpeed = 0;
    }

    public int scrolling() { return scroll; }
    public boolean seen(Node node, int y, int h) { return y + h > scroll() && y < scroll() + node.size[1]; }
    public boolean over() { return held != null || under() != null; }

    public boolean on(String key) {
        Node node = find(hover);
        return node != null && key.equals(node.key) && !closing && !parked;
    }

    public boolean pointing(String start) {
        Node node = find(hover);
        return node != null && node.key != null && node.key.startsWith(start) && !parked;
    }

    public boolean typing() {
        Node node = find(focus);
        return node != null && node.edit != null;
    }

    public void blur() {
        dirty |= focus != 0;
        parked = false;
        focus = 0;
    }

    public float now() { return now; }
    public boolean still() { return still; }
    public boolean living() { return living; }
    public void copy(String text) { host.clipboard(text); }
    public String paste() { return host.clipboard(); }
    public float shift(Paint.Item item, boolean down) { return (item.on() < 0 ? 0 : quads.shift(item.on(), now, down)) + (down ? (scroll() - base) * dot * item.factor() : 0); }

    public boolean shown() { return closing ? (now - closed) * 1000 < LEAVING / 2 : calm || still || turning || (now - opened) * 1000 > LEAVING / 2; }

    public void close(float now) {
        if (closing) return;
        risen = still ? NEVER : (now - opened) * 1000;
        closed = now;
        closing = true;
    }

    public boolean gone(float now) { return closing && (still || plain || (now - closed) * 1000 > LEAVING); }

    public void invalidate() { dirty = true; }

    public void reset() {
        quads.forget();
        dirty = fresh = true;
    }

    public boolean frame(float now, int width, int height, int scale, boolean still, boolean plain) {
        this.now = now;
        int dot = 1;
        while (dot < Math.min(scale, 15) && (calm || width / (dot + 1) >= 456 && height / (dot + 1) >= 256)) dot++;
        if (width != this.width || height != this.height || dot != this.dot || plain != this.plain || still != this.still) {
            boolean glides = calm && width == this.width && height == this.height && plain == this.plain && still == this.still;
            this.width = width;
            this.height = height;
            this.dot = dot;
            this.plain = plain;
            this.still = still;
            if (glides) dirty = true;
            else reset();
        }
        if (living != (host.living() && !plain)) {
            living = !living;
            dirty = true;
        }
        boolean changed = dirty |= view.stale();
        for (int i = 0; dirty && i < 4; i++) repaint();
        float rise = closing ? risen : still || calm ? NEVER : (now - opened) * 1000, fall = closing ? still ? NEVER : (now - closed) * 1000 : -fallen;
        frame.putFloat(0, now).putInt(4, since(rise, fall)).putInt(8, width | height << 14 | dot << 28).putInt(12, (turning ? 1 : 0) | (covered ? 2 : 0) | (still ? 4 : 0));
        frame.putFloat(16, (scroll() - base) * dot);
        Chart chart = paint.chart;
        if (chart != null) {
            chart.lens.aim(now, still, dot);
            frame.putFloat(20, chart.lens.zoom).putFloat(24, chart.lens.left).putFloat(28, chart.lens.top);
        }
        return changed;
    }

    private static int since(float rise, float fall) { return (int) Math.clamp(rise * 8, 0, 65535) | (int) Math.floor(Math.clamp(fall * 8, -32768, 32767)) << 16; }

    public ByteBuffer frame() { return frame; }
    public void again() { frame(now, width, height, dot, still, plain); }
    public ByteBuffer settled(ByteBuffer out) { return out.put(frame.rewind()).putFloat(0, now + 60).putInt(4, since(NEVER, -NEVER)).flip(); }
    public Chart chart() { return paint == null ? null : paint.chart; }
    public List<Paint.Label> labels() { return paint.labels; }
    public List<Paint.Item> items() { return paint.items; }
    private Supplier<Integer> coins;
    public void coins(Supplier<Integer> coins) { this.coins = coins; }
    Integer coins() { return coins == null ? null : coins.get(); }
    public List<Paint.Body> bodies() { return paint == null ? List.of() : paint.bodies; }
    public Theme theme() { return theme; }
    Node window() { return window; }
    public boolean clouded() { return paint != null && paint.clouded; }
    public Type type() { return host.type(); }
    public Tray tray() { return host.tray(); }
    public boolean sprites() { return paint != null && paint.sprites; }
    void tick() { host.tick(); }
    boolean dragged(Node node) { return held != null && held.id == node.id; }
    public float scrolled() { return (scroll - base) * dot; }
    public int scrolled(float factor) { return Math.abs(factor) == 1 ? Math.round(scrolled() * factor) : Math.round((scroll - base) * factor) * dot; }
    public String title() { return view.title(); }

    private float scroll() { return scroll + Motion.offset(Motion.GLIDE, Math.max(0, now - scrollStart), Motion.length(Motion.GLIDE), scrollFrom, scrollSpeed); }

    private void repaint() {
        dirty = false;
        Node root = Node.stack(view.build(this).key("view")).center();
        cramped = root.kids.getFirst().wide() > wide() || root.kids.getFirst().high() > high();
        if (cramped) root = Node.stack(cramped()).center();
        root.layout(host.type(), 0, 0, width / dot, height / dot);
        window = root.kids.getFirst();
        for (Node menu : window.kids) if (menu.from != null) {
            int top = menu.from.at[1] - scroll, below = top + menu.from.size[1], tall = menu.size[1];
            menu.layout(host.type(), menu.from.at[0], below + tall > window.at[1] + window.size[1] - 8 ? top - tall - 2 : below, menu.size[0], tall);
        }
        Node old = scroller;
        trail = find(keyboard ? focus : hover);
        spots.clear();
        scroller = null;
        if (Math.abs(scroll - base) > 2000) {
            quads.slide((scroll - base) * dot);
            base = scroll;
        }
        paint = new Paint(quads, host.type(), host.tray(), theme, dot, plain);
        paint.scrolled = scrolled();
        paint.clip(0, 0, width / dot + 1, height / dot + 1);
        quads.begin();
        root.id = 1;
        draw(root, 0, 0, width / dot + 1, height / dot + 1, false, true);
        if (held == null) for (Spot spot : spots) if (spot.node.id == (keyboard ? focus : hover) && spot.node.tip != null) tip(spot.node, spot.scrolls);
        reach = scroller == null ? 0 : Math.max(0, scroller.lines - scroller.size[1]);
        if (scroll > reach) glide(reach);
        if (old != null && scroller == null) jump(0);
        quads.finish(now, still, fresh, turned);
        fresh = turned = false;
        if (held != null && (held.grip == null || find(held.id) != null)) held = find(held.id);
        if (hover != 0 && find(hover) == null) hover = 0;
        if (wanted.length > 0) {
            for (Spot spot : spots) if (wanted[0].equals(spot.node.key) && (wanted.length == 1 || wanted[1].equals(spot.node.parent.key))) focus(spot.node);
            wanted = new String[0];
        }
        Node typing = find(focus);
        if (typing == null || typing.edit == null) host.writing(false, 0, 0, 0, 0);
        else host.writing(true, typing.at[0] * dot, typing.at[1] * dot, typing.size[0] * dot, typing.size[1] * dot);
        if (held == null) point(pointerX, pointerY);
    }

    private void draw(Node node, int left, int top, int right, int bottom, boolean scrolls, boolean shown) {
        if (node.modal) {
            spots.clear();
            window = node;
        }
        if (node.active()) spots.add(new Spot(node, Math.max(left, node.at[0]), scrolls ? node.at[1] : Math.max(top, node.at[1]),
            Math.min(right, node.at[0] + node.size[0]), scrolls ? node.at[1] + node.size[1] : Math.min(bottom, node.at[1] + node.size[1]), scrolls));
        int index = 0;
        for (Node kid : node.kids) {
            kid.parent = node;
            kid.id = node.id * 1000003 + (kid.key != null ? Paint.number(kid.key) : ++index);
        }
        if (scrolls && (node.at[1] + node.size[1] <= near || node.at[1] >= far)) shown = false;
        if (shown) {
            paint.enter(node.id, node.at[0], node.at[1], node.size[0], node.size[1]);
            if (node.unit > 0) paint.pixels(node.left, node.top, node.unit);
            if (node.id == refused) paint.nudge(nudges);
            if (node.pace >= 0) paint.pace(node.pace, node.known, node.pushX, node.pushY);
            if (node.text() != null) words(node);
            if (node.paint != null) node.paint.accept(paint);
        }
        boolean marked = paint.marked();
        if (node.scrolls) {
            scroller = node;
            left = node.at[0];
            top = node.at[1];
            right = left + node.size[0];
            bottom = top + node.size[1];
            int spare = Math.min(node.size[1], AHEAD);
            near = top + (int) Math.min(scroll(), scroll) - spare;
            far = bottom + (int) Math.max(scroll(), scroll) + spare;
            scrolls = true;
            paint.clip(left, top, right, bottom);
            paint.flow(-1, base);
        }
        if (shown && node.under != null) node.under.accept(paint);
        marked |= paint.marked();
        for (Node kid : node.kids) draw(kid, left, top, right, bottom, scrolls, shown);
        if (!node.scrolls) {
            if (!marked && shown) mark(node);
            return;
        }
        paint.flow(0, 0);
        paint.clip(0, 0, width / dot + 1, height / dot + 1);
        if (!marked) mark(node);
        int more = node.lines - node.size[1], track = node.size[1], thumb = Math.max(12, track * track / Math.max(1, node.lines));
        if (more <= 0) return;
        paint.enter(node.id, node.at[0], node.at[1], node.size[0], node.size[1]);
        paint.flow((float) (track - thumb) / more, base);
        int wide = node.rail % 2 == 0 ? 4 : 3;
        paint.box(node.size[0] - (node.rail + wide) / 2, 0, wide, thumb).fill(theme.line);
        paint.flow(0, 0);
    }

    private void words(Node node) {
        for (int i = 0; i < node.words().size(); i++) {
            String line = node.words().get(i);
            int free = node.align == 0 ? 0 : node.size[0] - node.scale * (host.type().width(line, node.isBold()) - 1);
            paint.text(line, Math.max(0, free) / 2, i * Node.LINE * node.scale, node.size[0] + node.scale, node.color, node.scale, node.isBold());
        }
    }

    private void tip(Node node, boolean scrolls) {
        String name = node.lock == null ? node.tip : node.id == refused ? refusal : node.lock;
        int w = host.type().width(name, false) + 13, up = scrolls ? scroll : 0, x = node.at[0] + (node.size[0] - w) / 2, y = node.at[1] - 18;
        if (node.beside) {
            x = node.at[0] + node.size[0] + 4;
            if (x + w > window.at[0] + window.size[0] - 4) x = node.at[0] - 4 - w;
            y = node.at[1] + (node.size[1] - 15) / 2;
        } else if (y - up < 2) y = node.at[1] + node.size[1] + 3;
        paint.clip(0, 0, width / dot + 1, height / dot + 1);
        paint.enter(Paint.number("tip"), Math.clamp(x, 2, Math.max(2, wide() - w - 2)), y, w, 15);
        if (scrolls) paint.flow(-1, base);
        paint.cover(0, 0, w, 15);
        Kit.plate(paint, w, 15);
        paint.text(name, 7, 4, w, Theme.TEXT);
        paint.flow(0, 0);
    }

    private Node cramped() {
        int wide = host.type().width(CRAMPED, false) + 19;
        return Node.stack().size(wide, 23).key("cramped").paint(p -> {
            Kit.plate(p, wide, 23);
            p.text(CRAMPED, 10, 8, wide, Theme.TEXT);
        });
    }

    private void mark(Node node) {
        if (!node.active() || node.ringed || node.edit != null || !focused(node)) return;
        paint.enter(node.id, node.at[0], node.at[1], node.size[0], node.size[1]);
        boolean roomy = node.size[1] > ROW && node.at[0] - 4 >= window.at[0] && node.at[1] - 4 >= window.at[1]
            && node.at[0] + node.size[0] + 4 <= window.at[0] + window.size[0] && node.at[1] + node.size[1] + 4 <= window.at[1] + window.size[1];
        int in = roomy ? 0 : 3;
        paint.focus(in, in, node.size[0] - 2 * in, node.size[1] - 2 * in);
    }

    private Node find(long id) {
        for (Spot spot : spots) if (spot.node.id == id) return spot.node;
        return null;
    }

    public boolean hovered(Node node) { return node.id == hover && !closing; }
    public boolean focused(Node node) { return node.id == focus && (keyboard || node.edit != null); }
    public String focus() {
        Node node = keyboard ? find(focus) : null;
        return node == null || node.key == null ? "" : node.key;
    }
    public boolean pressed(Node node) { return node.id == press && press == hover; }
    public boolean within(Node node) {
        for (Node at = trail; at != null && !closing; at = at.parent) if (at.id == node.id) return true;
        return false;
    }
    public void focusNext(String... keys) { wanted = keys; }
    private Node active() {
        Node node = keyboard ? find(focus) : find(hover);
        return node != null ? node : find(focus);
    }

    public void point(double x, double y) {
        double fromX = pointerX, fromY = pointerY;
        pointerX = x;
        pointerY = y;
        if (x != fromX || y != fromY) unpark();
        if (held != null && held.grip != null) {
            pulled += Math.abs(x - fromX) + Math.abs(y - fromY);
            held.grip.pull((x - fromX) / dot, (y - fromY) / dot, now);
            return;
        }
        if (held == null && press != 0 && Math.hypot(x - grabX, y - grabY) > 3 * dot) {
            Node node = find(press);
            if (node != null && node.pull != null) held = node;
        }
        if (held != null && held.pull != null) {
            held.pull.to(x / dot, y / dot, false);
            dirty = true;
            return;
        }
        if (held != null) {
            held.drag.accept(Math.clamp((x / dot - held.at[0]) / held.size[0], 0, 1));
            dirty = true;
            return;
        }
        Node under = under();
        long id = under == null ? 0 : under.id;
        int over = under == null || under.cell == 0 ? -1 : (int) ((y / dot + scroll - under.at[1]) / under.cell) * under.columns + (int) ((x / dot - under.at[0]) / under.across);
        if (over >= 0 && (over >= under.cells || (x / dot - under.at[0]) / under.across >= under.columns)) over = -1;
        if (id == hover && over == cell) return;
        if (id != hover) refused = 0;
        hover = id;
        cell = over;
        dirty = true;
    }

    private void refuse(Node node) {
        if (node.busy) return;
        refused = node.id;
        nudges++;
        String line = patience.button(node.lock, node.key);
        refusal = line == null ? node.lock : line;
        if (node.told != null) node.told.accept(line);
        dirty = true;
    }

    private void unpark() {
        dirty |= parked;
        parked = false;
    }

    private boolean inside(Node node) {
        double x = pointerX / dot, y = pointerY / dot;
        return x >= node.at[0] && y >= node.at[1] && x < node.at[0] + node.size[0] && y < node.at[1] + node.size[1];
    }

    private Node under() {
        double x = pointerX / dot, y = pointerY / dot;
        for (int i = spots.size() - 1; i >= 0; i--) {
            Spot spot = spots.get(i);
            double down = spot.scrolls ? y + scroll : y;
            if (spot.scrolls && (y < scroller.at[1] || y >= scroller.at[1] + scroller.size[1])) continue;
            if (x >= spot.left && x < spot.right && down >= spot.top && down < spot.bottom) return spot.node;
        }
        return null;
    }

    public boolean press(boolean second) { return press(second, false); }

    public boolean press(boolean second, boolean twice) {
        this.second = second;
        Node node = twice && !second ? under() : null;
        if (node == null || node.twice == null) return press();
        node.twice.run();
        dirty = true;
        return true;
    }

    public boolean press() {
        if (closing) return false;
        keyboard = parked = false;
        dirty = true;
        Node node = under();
        if (node != null && node.twin != null) node = node.twin;
        focus = node == null ? 0 : node.id;
        if (node == null) {
            if (window != null && !inside(window) && !(window.modal && view.escape())) host.close();
            return true;
        }
        press = node.id;
        grabX = pointerX;
        grabY = pointerY;
        if (node.id == hover && node.grip != null) {
            held = node;
            pulled = 0;
            node.grip.take(now);
        } else if (node.id == hover && node.drag != null && node.lock == null) {
            held = node;
            point(pointerX, pointerY);
        }
        return true;
    }

    public void drop() {
        if (held != null && held.grip != null) held.grip.leave(now);
        held = null;
        press = 0;
    }

    public void release() {
        Node node = find(press);
        Node over = find(hover);
        boolean act = node != null && (held == null || held.grip != null && pulled < 3 * dot) && over != null && (over == node || over.twin == node);
        press = 0;
        if (held != null && held.grip != null) held.grip.leave(now);
        if (held != null && held.pull != null) held.pull.to(pointerX / dot, pointerY / dot, true);
        held = null;
        dirty = true;
        Runnable run = node == null ? null : second && node.second != null ? node.second : node.act;
        second = false;
        if (act && run != null) {
            if (node.lock == null) run.run();
            else refuse(node);
        }
        point(pointerX, pointerY);
    }

    public void wheel(double lines) {
        unpark();
        Node under = under(), rolls = under;
        while (rolls != null && rolls.roll == null) rolls = rolls.parent;
        if (under != null && under.grip != null) under.grip.zoom(lines, pointerX / dot - under.at[0], pointerY / dot - under.at[1], now);
        else if (rolls != null) {
            rolls.roll.accept((int) Math.signum(lines));
            dirty = true;
        } else roll(lines);
    }

    private void roll(double lines) {
        int step = scroller == null || scroller.cell == 0 ? 1 : scroller.cell;
        rolled -= lines * (step == 1 ? 26 : 2);
        int whole = (int) Math.round(rolled);
        rolled -= whole;
        glide(Math.round((float) scroll / step + whole) * step);
    }

    private void glide(int to) {
        int target = Math.clamp(to, 0, reach);
        if (target == scroll) return;
        float t = Math.max(0, now - scrollStart), d = Motion.length(Motion.GLIDE), from = scrollFrom, speed = scrollSpeed;
        scrollFrom = still ? 0 : scroll() - target;
        scrollSpeed = still ? 0 : Motion.speed(Motion.GLIDE, t, d, from, speed);
        int most = scroller == null ? 0 : scroller.size[1] * 2;
        scrollFrom = Math.clamp(scrollFrom, -most, most);
        dirty |= scroller != null && (scroller.cell > 0 || scroller.at[1] + Math.min(target, target + scrollFrom) < near || scroller.at[1] + scroller.size[1] + Math.max(target, target + scrollFrom) > far);
        scroll = target;
        scrollStart = now;
        point(pointerX, pointerY);
    }

    public boolean key(Key key, boolean shift, boolean word) {
        if (closing) return false;
        if (cramped) {
            if (key == Key.ESCAPE) host.close();
            return true;
        }
        Node node = find(focus);
        dirty = true;
        keyboard |= key == Key.MENU;
        if (view.key(key)) return true;
        String typed = node == null || node.edit == null ? "" : node.edit.text();
        if (node != null && node.edit != null && node.edit.key(key, shift, word, host)) {
            parked &= typed.equals(node.edit.text());
            return true;
        }
        keyboard |= key != Key.ESCAPE;
        switch (key) {
            case TAB -> move(shift ? -1 : 1);
            case UP, DOWN -> {
                int way = key == Key.UP ? -1 : 1;
                if (node != null && node.roll != null) node.roll.accept(-way);
                else go(1, way);
            }
            case LEFT, RIGHT -> {
                int way = key == Key.LEFT ? -1 : 1;
                if (node != null && node.step != null && node.lock == null) node.step.accept(way);
                else go(0, way);
            }
            case HOME -> focus(stops().getFirst());
            case END -> focus(stops().getLast());
            case PAGE_UP, PAGE_DOWN -> glide(scroll + (key == Key.PAGE_UP ? -1 : 1) * (scroller == null ? 0 : scroller.size[1]));
            case ENTER -> {
                if (node == null || node.act == null) return node != null;
                if (node.lock == null) node.act.run();
                else refuse(node);
            }
            case ESCAPE -> {
                if (!view.escape()) host.close();
            }
            case MENU -> {
                if (node == null || node.second == null || node.lock != null) return false;
                node.second.run();
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    public void type(String text) {
        if (closing || cramped) return;
        dirty = true;
        if (view.takes(text)) return;
        Node node = find(focus);
        if (text.equals(" ") && (node == null || node.edit == null)) {
            key(Key.ENTER, false, false);
            return;
        }
        Edit edit = writing();
        if (edit == null) return;
        edit.insert(text);
        parked = false;
    }

    public void draft(String text, int caret) {
        Edit edit = text.isEmpty() && (find(focus) == null || find(focus).edit == null) ? null : writing();
        if (edit == null) return;
        edit.draft(text, caret);
        dirty = true;
    }

    private Edit writing() {
        Node node = find(focus);
        if (node != null && node.edit != null) return node.edit;
        for (Spot spot : List.copyOf(spots)) if (view.typing().equals(spot.node.key)) focus(node = spot.node);
        return node == null ? null : node.edit;
    }

    private void move(int way) {
        List<Node> stops = stops();
        if (stops.isEmpty()) return;
        int at = way > 0 ? -1 : stops.size();
        for (int i = 0; i < stops.size(); i++) if (stops.get(i).id == focus) at = i;
        focus(stops.get(Math.floorMod(at + way, stops.size())));
    }

    private void go(int axis, int way) {
        Spot from = null, best = null;
        for (Spot spot : spots) if (spot.node.id == focus) from = spot;
        int least = Integer.MAX_VALUE;
        for (Spot spot : spots) {
            if (from == null || spot.node.twin != null) continue;
            int ahead = way > 0 ? apart(from, spot, axis) : apart(spot, from, axis), aside = Math.max(0, Math.max(apart(from, spot, 1 - axis), apart(spot, from, 1 - axis)));
            int far = ahead + 2 * aside + (spot.scrolls == from.scrolls ? 0 : 1 << 20);
            if (ahead < 0 || aside > 0 && (axis == 0 || !spot.scrolls || !from.scrolls) || far >= least) continue;
            least = far;
            best = spot;
        }
        if (best != null) focus(best.node);
        else if (from == null || axis == 0) move(way);
    }

    private int apart(Spot one, Spot next, int axis) {
        int up = axis == 0 ? 0 : (next.scrolls ? scroll : 0) - (one.scrolls ? scroll : 0);
        return next.node.at[axis] - up - one.node.at[axis] - one.node.size[axis];
    }

    public int[] aim(String name) {
        Node named = spots.stream().map(Spot::node).filter(node -> name.equals(node.key) || name.equals(node.label)).findFirst()
            .orElseThrow(() -> new IllegalArgumentException("Nothing here is called " + name + ". There is " + spots.stream().map(spot -> spot.node.key + " (" + spot.node.label + ")").toList()));
        Spot spot = spots.stream().filter(one -> one.node == (named.twin == null ? named : named.twin)).findFirst().orElseThrow();
        bring(spot);
        return new int[] {(spot.left + spot.right) * dot / 2, (spot.top + spot.bottom - (spot.scrolls ? 2 * scroll : 0)) * dot / 2};
    }

    private void bring(Spot spot) {
        if (spot.scrolls) glide(Math.min(Math.max(scroll, spot.bottom - scroller.at[1] - scroller.size[1]), spot.top - scroller.at[1]));
    }

    private List<Node> stops() { return spots.stream().map(Spot::node).filter(node -> node.twin == null).toList(); }

    private void focus(Node node) {
        focus = node.id;
        dirty = true;
        parked = node.edit == null;
        for (Spot spot : List.copyOf(spots)) if (spot.node == node) bring(spot);
    }

    public String[] spoken() {
        Node node = active();
        if (node == null) return new String[] {view.title(), "", "", ""};
        if (node.twin != null) node = node.twin;
        List<Node> stops = stops();
        String state = node.value.isEmpty() ? node.label : node.label + ", " + node.value;
        return new String[] {state + (node.lock == null ? "" : ", locked"), node.role, "%d of %d".formatted(stops.indexOf(node) + 1, stops.size()), node.lock == null ? node.help : node.lock};
    }
}
