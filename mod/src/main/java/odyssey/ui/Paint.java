package odyssey.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;

public final class Paint {
    public record Label(String text, boolean bold, int x, int y, int scale, int color, int outline, int clip0, int clip1, float factor) {}

    public record Item(Object icon, int on, int x, int y, int w, int h, Turn turn, int clip0, int clip1, float factor) {}

    public record Body(int tier, int radius, int side, int left) {}

    public final Theme theme;
    public final List<Item> items = new ArrayList<>();
    public final List<Label> labels = new ArrayList<>();
    public final List<Body> bodies = new ArrayList<>();
    final Quads quads;
    final Type type;
    private static final int NUDGE = 3;
    private final Tray tray;
    boolean sprites;
    final int dot;
    int clip0, clip1;
    float factor, scrolled;
    private int lift;
    Chart chart;
    boolean clouded;
    private long id;
    private long order;
    private int x, y, w, h, left, top, unit, pace, pushX, pushY, nudge;
    private boolean plain, same, known, marked, outline;

    Paint(Quads quads, Type type, Tray tray, Theme theme, int dot, boolean plain) {
        this.quads = quads;
        this.type = type;
        this.tray = tray;
        this.theme = theme;
        this.dot = dot;
        this.plain = plain;
    }

    void enter(long id, int x, int y, int w, int h) {
        this.id = id;
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        left = x * dot;
        top = y * dot;
        unit = dot;
        pace = -1;
        nudge = 0;
        order = 0;
        marked = false;
    }

    void pixels(int left, int top, int unit) {
        this.left = left;
        this.top = top;
        this.unit = unit;
    }

    void nudge(int times) {
        id = id * 31 + times;
        nudge = times % 2 == 0 ? -NUDGE : NUDGE;
    }

    void pace(int curve, boolean known, int pushX, int pushY) {
        pace = curve;
        this.known = known;
        this.pushX = pushX;
        this.pushY = pushY;
    }

    public Quads pixels(int x, int y, int w, int h) { return own(quads.add(id * 31 + ++order, Quads.BOX, x, y, w, h, clip0, clip1)); }
    void flow(float factor, int base) {
        this.factor = factor;
        lift = Math.round(base * factor) * dot;
    }

    public void part(int n) { order = (n + 1L) << 6; }
    public void part(String name) { order = number(name); }

    public void same(String name, Runnable draw) {
        long was = id, at = order;
        id = number(name);
        order = 0;
        same = true;
        draw.run();
        same = false;
        order = at;
        id = was;
    }

    public void outlined(Runnable draw) {
        boolean was = outline;
        outline = true;
        draw.run();
        outline = was;
    }

    public static long number(String name) {
        long out = 0xCBF29CE484222325L;
        for (int i = 0; i < name.length(); i++) out = (out ^ name.charAt(i)) * 0x100000001B3L;
        return out;
    }

    public void inside(int x, int y, int w, int h, Runnable draw) {
        int left = clip0, right = clip1;
        edges(this.left + x * unit, top + y * unit, this.left + (x + w) * unit, top + (y + h) * unit);
        draw.run();
        clip0 = left;
        clip1 = right;
    }

    void clip(int left, int top, int right, int bottom) { edges(left * dot, top * dot, right * dot, bottom * dot); }

    private void edges(int left, int top, int right, int bottom) {
        clip0 = Quads.pair(Math.max(0, left), Math.max(0, top));
        clip1 = Quads.pair(Math.min(65535, right), Math.min(65535, bottom));
    }

    public Quads box(int x, int y, int w, int h) { return add(id * 31 + ++order, Quads.BOX, x, y, w, h); }
    public Quads back(int x, int y, int w, int h, int tint) { return add(id * 31 + ++order, Quads.BACK, x, y, w, h).fill(tint); }
    public void mark(Icon icon, int x, int y, int color) {
        icon(icon, x - icon.left, y - icon.above, color);
    }
    public Quads icon(Icon icon, int x, int y, int color) { return add(id * 31 + ++order, Quads.ICON, x, y, 9, 9).fill(color).dots(icon.top, icon.middle, icon.bottom).outline(outline ? unit : 0); }
    public void thing(Thing thing, int x, int y) { thing(thing, x, y, 1); }

    public void thing(Thing thing, int x, int y, double light) { thing(thing, x, y, light, 1); }

    public void thing(Thing thing, int x, int y, double light, int scale) {
        int wasLeft = left, wasTop = top, wasUnit = unit, edge = scale > 2 ? Thing.BARE : Thing.PLAIN, u = thing.left(edge), v = thing.top(edge);
        pixels(left + x * unit, top + y * unit, unit * scale);
        if (plain || theme.contrast) mark(thing.mark, (thing.wide - thing.mark.wide) / 2, (thing.tall - thing.mark.tall) / 2, Color.alpha(theme.icon(thing.mark.hue), light));
        else add(id * 31 + ++order, Quads.GLYPH, 0, 0, thing.wide, thing.tall).fill(Color.alpha(Theme.WHITE, light)).glyph(u | v << 16, u + thing.wide | v + thing.tall << 16, 0, false, 0).face();
        pixels(wasLeft, wasTop, wasUnit);
    }

    public void art(Art art, int x, int y, IntUnaryOperator color) {
        for (Art.Plane plane : art.planes) add(id * 31 + ++order, Quads.ICON, x, y, 9, 9).fill(color.applyAsInt(plane.key())).dots(plane.top(), plane.middle(), plane.bottom());
    }
    public boolean plain() { return plain; }
    public int[] place(int x, int y) { return new int[] {this.x + x, this.y + y}; }
    public void chart(Chart chart, int x, int y, int w, int h) {
        this.chart = chart;
        chart.frame((this.x + x) * dot, (this.y + y) * dot, w * dot, h * dot);
        add(id * 31 + ++order, Quads.CHART, x, y, w, h);
    }
    boolean marked() { return marked; }

    public void focus(int x, int y, int w, int h) {
        marked = true;
        box(x - 3, y - 3, w + 6, h + 6).ring(Theme.WHITE);
    }

    public Quads sprite(Object icon, int x, int y, int tint) { return sprite(icon, x, y, 1, tint); }

    public Quads sprite(Object icon, int x, int y, int scale, int tint) {
        sprites = true;
        int before = quads.count(), size = 16 * scale;
        Quads quad = add(id * 31 + ++order, Quads.ITEM, x, y, size, size).fill(tint);
        if (!plain && tray != null) return quad.item(tray.find(icon), tray.size());
        items.add(new Item(icon, quads.count() > before ? before : -1, (this.x + x) * dot, (this.y + y) * dot + lift, size, size, null, clip0, clip1, factor));
        return quad;
    }

    public void item(Object icon, int x, int y) { model(icon, x, y, 16, 16, null); }
    public void model(Object icon, int x, int y, int w, int h, Turn turn) { items.add(new Item(icon, -1, (this.x + x) * dot, (this.y + y) * dot + lift, w, h, turn, clip0, clip1, factor)); }

    void body(int tier, float radius, int side, int x, int y, int fine, float light) {
        if (plain) return;
        int texels = side * unit / fine, from = bodies.isEmpty() ? 0 : bodies.getLast().left + bodies.getLast().side, wasLeft = left, wasTop = top, wasUnit = unit;
        bodies.add(new Body(tier, Math.round(radius * unit / fine), texels, from));
        pixels(left + x * unit - texels * fine / 2, top + y * unit - texels * fine / 2, fine);
        add(id * 31 + ++order, Quads.GLYPH, 0, 0, texels, texels).fill(Color.alpha(Theme.WHITE, light)).glyph(from, from + texels | texels << 16, Quads.SHELF, false, 0);
        pixels(wasLeft, wasTop, wasUnit);
    }

    void cover(int x, int y, int w, int h) {
        int l = left + x * dot, t = shown(top + y * dot + lift, factor), r = l + w * dot, b = t + h * dot;
        labels.removeIf(one -> one.x < r && one.x + type.width(one.text, one.bold) * one.scale > l && shown(one.y, one.factor) < b && shown(one.y, one.factor) + 8 * one.scale > t);
        items.removeIf(one -> one.turn == null && one.x < r && one.x + one.w * dot > l && shown(one.y, one.factor) < b && shown(one.y, one.factor) + one.h * dot > t);
    }

    private int shown(int y, float factor) { return y + Math.round(scrolled * factor); }

    public int width(String text) { return type.width(text, false); }
    public String where() { return x + "," + y + " " + w + "x" + h; }

    public int bold(String text, int x, int y, int room, int color) { return text(text, x, y, room, color, 1, true); }
    public int text(String text, int x, int y, int room, int color) { return text(text, x, y, room, color, 1, false); }
    public int text(String text, int x, int y, int room, int left, int right, int scale) { return text(text, x, y, room, left, right, scale, false); }

    public Quads picture(int page, int u, int v, int w, int h, int x, int y, int wide, int tall, int tint) {
        return own(quads.add(id * 31 + ++order, Quads.GLYPH, left + x, top + y, wide, tall, clip0, clip1)).fill(tint).glyph(u | v << 16, u + w | v + h << 16, page, false, 0);
    }

    public Quads face(int u, int v, int texels, int x, int y, int size, int tint) {
        return add(id * 31 + ++order, Quads.GLYPH, x, y, size, size).fill(tint).glyph(u | v << 16, u + texels | v + texels << 16, 0, false, 0).face();
    }

    int text(String text, int x, int y, int room, int color, int scale, boolean bold) { return text(text, x, y, room, color, color, scale, bold); }

    private int text(String text, int x, int y, int room, int color, int end, int scale, boolean bold) {
        String shown = cut(text, room / scale, bold);
        int left = this.left + x * unit, top = this.top + y * unit + lift, size = unit * scale, before = quads.count();
        boolean below = outline && bold;
        if (plain || below && !glyphs(shown, true, left, top, size, color & 0xFF000000, end & 0xFF000000, 0, true) || !glyphs(shown, bold, left, top, size, color, end, scale > 1 && !outline ? size : 0, outline && !below)) {
            quads.trim(before);
            labels.add(new Label(shown, bold, left, top, size, color, outline ? unit : 0, clip0, clip1, factor));
        }
        return type.width(shown, bold) * scale;
    }

    private boolean glyphs(String shown, boolean bold, int left, int top, int size, int color, int end, int shadow, boolean outline) {
        long word = id * 31 + ++order;
        float across = type.width(shown, bold);
        return type.shape(shown, bold, new Type.Glyphs() {
            private int index;

            @Override
            public void glyph(float x0, float y0, float x1, float y1, int u0, int v0, int u1, int v1, int page, boolean gray) {
                int gx = Math.round(left + x0 * size), gy = Math.round(top + y0 * size);
                Quads quad = own(quads.add((word * 31 + ++index) * 0x9E3779B97F4A7C15L + (u0 << 16 | v0 | page << 25), Quads.GLYPH, gx, gy, Math.round(left + x1 * size) - gx,
                    Math.round(top + y1 * size) - gy, clip0, clip1)).fill(end == color ? color : Color.mix(color, end, Math.clamp(x0 / across, 0, 1))).glyph(u0 | v0 << 16, u1 | v1 << 16, page, gray, shadow).outline(outline ? unit : 0).scroll(factor);
                if (end != color) quad.toward(Color.mix(color, end, Math.clamp(x1 / across, 0, 1)));
            }
        });
    }

    private String cut(String text, int room, boolean bold) {
        if (type.width(text, bold) <= room) return text;
        int end = text.length();
        while (end > 0 && type.width(text.substring(0, end).stripTrailing() + "…", bold) > room) end = text.offsetByCodePoints(end, -1);
        return text.substring(0, end).stripTrailing() + "…";
    }

    private Quads add(long id, int kind, int x, int y, int w, int h) {
        Quads quad = quads.add(id, kind, left + x * unit, top + y * unit + lift, w * unit, h * unit, clip0, clip1).scroll(factor);
        if (unit != dot) quad.unit(unit);
        return own(quad);
    }

    private Quads own(Quads quad) {
        if (nudge != 0) return quad.nudge(nudge * dot);
        if (pace >= 0) return quad.gait(pace, known, pushX, pushY);
        return same ? quad.same() : quad;
    }
}
