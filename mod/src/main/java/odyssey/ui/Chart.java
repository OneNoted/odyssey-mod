package odyssey.ui;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.BitSet;

public final class Chart {
    public interface Upload { void put(int from, ByteBuffer data); }

    public static final int MAX = 36000, TILES = 160, GROUND = 1024, FIRST = GROUND + TILES + 1;
    private static final int WORLD = 1 << 21, PINNED = 3 << 21, INSET = 1 << 29, SHAPED = 1 << 13, OUTLINE = 1 << 15, FALLING = 1 << 12, BLOCK = 64, SHOWN = 0xFF000000, ALWAYS = Quads.pair(-32768, 32767);
    public static final int COVERS = 8;
    public final Lens lens;
    private ByteBuffer data = ByteBuffer.allocateDirect(MAX * Quads.BYTES).order(ByteOrder.nativeOrder());
    private final BitSet dirty = new BitSet(MAX / BLOCK + 1);
    private int pair, near, away, roamNear, roamAway;
    private int count = FIRST, kept = FIRST, at, band = ALWAYS;

    public Chart(Lens lens) {
        this.lens = lens;
        for (int i = 1; i < FIRST; i++) start(i, Quads.BOX | WORLD, 0, 0, 0, 0);
    }

    void frame(int x, int y, int w, int h) {
        at = 0;
        int from = Quads.pair(Math.max(0, x), Math.max(0, y)), to = Quads.pair(x + w, y + h);
        if (data.getInt(Quads.CLIP) == from && data.getInt(Quads.CLIP + 4) == to) return;
        put(Quads.CLIP, from).put(Quads.CLIP + 4, to);
        dirty.set(0);
    }

    public void cover(int index, int x, int y, int w, int h) {
        at = Quads.START + index * 8;
        int from = Quads.pair(x, y), to = Quads.pair(x + w, y + h);
        if (data.getInt(at) == from && data.getInt(at + 4) == to) return;
        put(0, from).put(4, to);
        dirty.set(0);
    }

    public int count() { return count; }
    public int pair() { return pair; }
    public void pair(int pages) { pair = pages; }
    public boolean dirty() { return !dirty.isEmpty(); }
    public void touch() { dirty.set(0, (count - 1) / BLOCK + 1); }

    public void send(Upload to) {
        for (int from = dirty.nextSetBit(0); from >= 0; from = dirty.nextSetBit(from + 1)) {
            int end = dirty.nextClearBit(from), first = from * BLOCK, last = Math.min(end * BLOCK, count);
            if (last > first) to.put(first * Quads.BYTES, data.slice(first * Quads.BYTES, (last - first) * Quads.BYTES).order(ByteOrder.nativeOrder()));
            from = end;
        }
        dirty.clear();
    }

    public void adopt(Chart fresh) {
        ByteBuffer mine = data;
        fresh.data.put(0, mine, 0, Quads.BYTES);
        fresh.data.put((GROUND + 1) * Quads.BYTES, mine, (GROUND + 1) * Quads.BYTES, TILES * Quads.BYTES);
        data = fresh.data;
        fresh.data = mine;
        count = kept = fresh.count;
        pair = fresh.pair;
        touch();
    }

    public void clear() {
        count = kept = FIRST;
        for (int i = 1; i <= GROUND; i++) data.putInt(i * Quads.BYTES + Quads.CURVE, 0);
    }

    public void ground(int slot, int x, int y, int w, int h, int color, boolean inside) {
        if (slot < GROUND) start(slot + 1, Quads.BOX | WORLD | (inside ? INSET : 0), x, y, w, h).fill(color);
    }

    public void rewind() { count = kept; }
    public void between(double from, double to) { band = Quads.pair((float) Math.clamp(from * 1024, -32768, 32767), (float) Math.clamp(to * 1024, -32768, 32767)); }
    public void always() {
        band = ALWAYS;
        extent(0, 0, 0, 0);
        roam(0, 0, 0, 0);
    }
    public void extent(int left, int top, int right, int bottom) {
        near = Quads.pair(left, top);
        away = Quads.pair(right, bottom);
    }
    public void roam(int left, int up, int right, int down) {
        roamNear = Quads.pair(-left, -up);
        roamAway = Quads.pair(right, down);
    }

    private Chart start(int index, int flags, int x, int y, int w, int h) {
        at = index * Quads.BYTES;
        for (int i = 0; i < Quads.BYTES; i += 4) data.putInt(at + i, 0);
        dirty.set(index / BLOCK);
        return put(Quads.AT, Quads.pair(x, y)).put(Quads.SIZE, Quads.pair(w, h)).put(Quads.CLIP, band).put(Quads.CURVE, SHOWN | 0xFF0000).put(Quads.FLAGS, flags);
    }

    private Chart add(int flags, int x, int y, int w, int h) { return start(count < MAX ? count++ : MAX - 1, flags, x, y, w, h); }
    private Chart put(int offset, int value) {
        data.putInt(at + offset, value);
        return this;
    }

    public void tile(int slot, int x, int y, int size, int u0, int v0, int u1, int v1) {
        int before = band, old = (GROUND + slot + 1) * Quads.BYTES;
        if (data.getInt(old + Quads.CURVE) != 0 && data.getInt(old + Quads.AT) == Quads.pair(x, y) && data.getInt(old + Quads.SIZE) == Quads.pair(size, size) && data.getInt(old + Quads.FILL + 4) == (u0 | v0 << 16)) return;
        band = ALWAYS;
        start(GROUND + slot + 1, Quads.TILE | WORLD, x, y, size, size).put(Quads.FILL, -1).put(Quads.FILL + 4, u0 | v0 << 16).put(Quads.FILL + 8, u1 | v1 << 16);
        band = before;
    }

    public void hide(int slot) {
        at = (GROUND + slot + 1) * Quads.BYTES;
        if (data.getInt(at + Quads.CURVE) >>> 24 == 0) return;
        put(Quads.CURVE, 0);
        dirty.set((GROUND + slot + 1) / BLOCK);
    }

    public Chart area(int x, int y, int w, int h) { return add(Quads.BOX | WORLD, x, y, w, h); }
    public Chart grow(int left, int top, int right, int bottom) { return shaped().put(Quads.MOVE, Quads.pair(left, top)).put(Quads.MOVE + 4, Quads.pair(right, bottom)); }
    public Chart fades(double from, double to) { return shaped().put(Quads.EXTRA, Quads.pair((float) from * 1024, (float) to * 1024)); }
    private Chart shaped() { return put(Quads.FLAGS, data.getInt(at + Quads.FLAGS) | SHAPED); }
    public Chart fill(int color) { return put(Quads.FILL, color).put(Quads.FILL + 4, color); }
    public Chart ring(int left, int right) { return put(Quads.FILL + 8, left).put(Quads.FILL + 12, right); }
    public void trail(int x0, int y0, int x1, int y1, int color) {
        boolean falling = x1 < x0 != y1 < y0;
        add(Quads.DOTS | WORLD | (falling ? FALLING : 0), Math.min(x0, x1), Math.min(y0, y1), Math.abs(x1 - x0), Math.abs(y1 - y0)).fill(color);
    }

    private Chart pin(int kind, int worldX, int worldY, int x, int y, int w, int h) { return add(kind | PINNED, x, y, w, h).put(Quads.CLIP + 4, Quads.pair(worldX, worldY)).put(Quads.MOVING, near).put(Quads.GROWING, away).put(Quads.MOVE, roamNear).put(Quads.GROW, roamAway); }
    public Chart box(int worldX, int worldY, int x, int y, int w, int h) { return pin(Quads.BOX, worldX, worldY, x, y, w, h); }
    public Chart cut(int dots) { return put(Quads.FLAGS, data.getInt(at + Quads.FLAGS) | dots << 3); }
    public void icon(int worldX, int worldY, Icon icon, int x, int y, int dot, int color) { icon(worldX, worldY, icon.top, icon.middle, icon.bottom, x, y, dot, color); }
    public void icon(int worldX, int worldY, int top, int middle, int bottom, int x, int y, int dot, int color) {
        pin(Quads.ICON, worldX, worldY, x, y, 9 * dot, 9 * dot).put(Quads.FILL, color).put(Quads.FILL + 4, top).put(Quads.FILL + 8, middle).put(Quads.FILL + 12, bottom);
    }

    public void thing(int worldX, int worldY, Thing thing, int x, int y, int dot, int tint) { thing(worldX, worldY, thing, x, y, dot, tint, true); }

    public void thing(int worldX, int worldY, Thing thing, int x, int y, int dot, int tint, boolean lined) {
        int edge = lined ? 1 : 0, u = thing.left(edge), v = thing.top(edge), w = thing.wide + 2 * edge, h = thing.tall + 2 * edge;
        pin(Quads.GLYPH | Quads.FACE, worldX, worldY, x - edge * dot, y - edge * dot, w * dot, h * dot).put(Quads.FILL, tint).put(Quads.FILL + 4, u | v << 16).put(Quads.FILL + 8, u + w | v + h << 16);
    }

    public void text(Type type, String text, int worldX, int worldY, int x, int y, int dot, int color) {
        type.shape(text, false, (x0, y0, x1, y1, u0, v0, u1, v1, page, gray) -> {
            if (page >> 1 != pair) return;
            int left = Math.round(x + x0 * dot), top = Math.round(y + y0 * dot);
            pin(Quads.GLYPH, worldX, worldY, left, top, Math.round(x + x1 * dot) - left, Math.round(y + y1 * dot) - top).put(Quads.FILL, color)
                .put(Quads.FILL + 4, u0 | v0 << 16).put(Quads.FILL + 8, u1 | v1 << 16).put(Quads.EXTRA, dot << 16).put(Quads.FLAGS, Quads.GLYPH | PINNED | page << 8 | OUTLINE | (gray ? 1 << 7 : 0));
        });
    }
}
