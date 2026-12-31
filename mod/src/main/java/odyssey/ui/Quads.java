package odyssey.ui;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

public final class Quads {
    public static final int BOX = 0, SOFT = 1, GLYPH = 2, ICON = 3, BACK = 4, TILE = 5, DOTS = 6, CHART = 7, ITEM = TILE | 1 << 16;
    public static final int BYTES = 80, MAX = 3200, LAYERS = 8, SHELF = LAYERS * 2 - 1, PICTURE = 13;
    static final int AT = 0, SIZE = 4, CLIP = 8, START = 16, CURVE = 20, MOVE = 24, GROW = 28, MOVING = 32, GROWING = 36, FLAGS = 40, EXTRA = 44, FILL = 48;
    static final int FACE = 1 << 13;
    private static final int FADE = 1 << 14, ACROSS = 1 << 16, SMOOTH = 1 << 17, GRAY = 1 << 7, OUTLINE = 1 << 15, HATCH = 1 << 28, SAME = 1 << 30, LINGERS = 1 << 31;
    private ByteBuffer data = ByteBuffer.allocateDirect(BYTES * MAX).order(ByteOrder.nativeOrder());
    private ByteBuffer old = ByteBuffer.allocateDirect(BYTES * MAX).order(ByteOrder.nativeOrder());
    private long[] ids = new long[MAX], oldIds = new long[MAX];
    private final boolean[] kept = new boolean[MAX];
    private final int[] first = new int[LAYERS + 1], pair = new int[LAYERS];
    private final int[] moved = new int[MAX];
    private boolean regrouped, lingers;
    private static final int CHART_ENDED = -2;
    private int count, oldCount, at, layers, chart;
    private boolean full, crowded;

    public int count() { return count; }
    public boolean full() { return full; }
    public int layers() { return layers; }
    public boolean crowded() { return crowded; }
    public int first(int layer) { return first[layer]; }
    public boolean chart(int layer) { return layer == chart - 1; }
    public int pair(int layer) { return pair[layer]; }
    public ByteBuffer data() { return data.slice(0, count * BYTES).order(ByteOrder.nativeOrder()); }

    void begin() {
        ByteBuffer data = old;
        long[] ids = oldIds;
        old = this.data;
        oldIds = this.ids;
        oldCount = count;
        this.data = data;
        this.ids = ids;
        count = 0;
    }

    public void linger() {
        lingers = true;
        for (int i = 0; i < count; i++) data.putInt(i * BYTES + FLAGS, data.getInt(i * BYTES + FLAGS) | LINGERS);
    }
    public void forget() { count = 0; }

    void trim(int to) { count = to; }

    Quads add(long id, int kind, int x, int y, int w, int h, int clip0, int clip1) {
        if (count == MAX) {
            count--;
            full = true;
        }
        ids[count] = id;
        at = count++ * BYTES;
        for (int i = 0; i < BYTES; i += 4) data.putInt(at + i, 0);
        return put(AT, pair(x, y)).put(SIZE, pair(w, h)).put(CLIP, clip0).put(CLIP + 4, clip1).put(FLAGS, kind).put(CURVE, segment(Motion.NONE, 0, 255, 255));
    }

    public Quads cut(int dots) { return flag(dots << 3); }
    public Quads fill(int color) { return fill(color, color); }
    public Quads fill(int top, int bottom) { return put(FILL, top).put(FILL + 4, bottom); }
    public Quads across(int left, int right) { return fill(left, right).flag(ACROSS); }
    public Quads ring(int color) { return ring(color, color); }
    public Quads ring(int left, int right) { return put(FILL + 8, left).put(FILL + 12, right); }
    Quads fade() { return flag(FADE); }
    Quads same() { return glide().flag(SAME); }
    Quads unit(int pixels) { return flag(pixels << 23); }
    public Quads hatch() { return flag(HATCH); }
    public Quads shoot(int dx, int dy, int dw, int dh) {
        return put(CURVE, segment(Motion.OUT, Motion.length(Motion.OUT), 255, 255)).put(MOVE, eighths(dx, dy)).put(GROW, eighths(dw, dh));
    }
    Quads gait(int curve, boolean known, int pushX, int pushY) {
        return put(CURVE, segment(curve, Motion.length(curve), known ? 255 : 0, 255)).put(MOVING, pair(pushX, pushY));
    }
    Quads soft(int pixels) { return put(EXTRA, data.getInt(at + EXTRA) & 0xFFFF | pixels << 16); }
    Quads scroll(float factor) { return put(EXTRA, data.getInt(at + EXTRA) & 0xFFFF0000 | Math.round(factor * 16384) & 0xFFFF); }
    Quads glyph(int from, int to, int page, boolean gray, int shadow) {
        return put(FILL + 4, from).put(FILL + 8, to).flag(page << 8 | (gray ? GRAY : 0)).soft(shadow);
    }
    Quads toward(int color) { return put(FILL + 12, color).flag(ACROSS); }
    Quads face() { return flag(FACE); }
    Quads outline(int dot) { return dot == 0 ? this : flag(OUTLINE).soft(dot); }
    public boolean outlined(int quad) { return (flags(quad) & OUTLINE) != 0; }
    public Quads smooth() { return flag(SMOOTH); }
    Quads dots(int top, int middle, int bottom) { return put(FILL + 4, top).put(FILL + 8, middle).put(FILL + 12, bottom); }

    Quads item(int from, int size) { return from == Tray.NOT_YET ? put(CURVE, data.getInt(at + CURVE) & 0xFFFFFF) : put(FILL + 4, from).put(FILL + 8, from + pair(size, size)); }

    void slide(int pixels) {
        for (int i = 0; i < count && pixels != 0; i++) data.putInt(i * BYTES + AT, pair(left(i), top(i) + pixels * factor(i)));
    }

    public Quads glide() { return put(CURVE, segment(Motion.GLIDE, Motion.length(Motion.GLIDE), 255, 255)); }
    Quads pour(float seconds, float dx, float dw) {
        return put(CURVE, segment(Motion.OUT, seconds, 255, 255)).put(MOVE, eighths(dx, 0)).put(GROW, eighths(dw, 0));
    }
    Quads light(float wait) { return put(CURVE, segment(Motion.OUT, .12f, 1, 255)).put(START, Float.floatToRawIntBits(wait)); }
    Quads loop(float dx) { return put(CURVE, segment(Motion.LOOP, Motion.length(Motion.LOOP), 255, 255)).put(MOVE, eighths(dx, 0)); }

    void finish(float now, boolean still, boolean fresh, boolean turned) {
        Arrays.fill(kept, 0, oldCount, false);
        int next = 0, painted = count;
        for (int i = 0; i < painted; i++) {
            at = i * BYTES;
            boolean stands = still || (data.getInt(at + CURVE) & 15) == Motion.NONE;
            int found = stands && !lingers ? -1 : find(ids[i], next);
            if (found >= 0) {
                kept[found] = true;
                next = found + 1;
            }
            if (stands) rest();
            else if (found >= 0) resume(found * BYTES, now, turned);
            else {
                put(MOVING, 0);
                put(START, Float.floatToRawIntBits(now + data.getFloat(at + START)));
                if (fresh && (data.getInt(at + CURVE) >>> 16 & 255) == 0) rest();
            }
        }
        boolean left = false;
        for (int i = 0; i < oldCount && lingers && !still; i++) if (!kept[i] && count < MAX) left |= leave(i, now);
        lingers = left;
        split();
    }

    private int find(long id, int hint) {
        for (int i = hint; i < oldCount; i++) if (oldIds[i] == id && !kept[i]) return i;
        for (int i = Math.min(hint, oldCount) - 1; i >= 0; i--) if (oldIds[i] == id && !kept[i]) return i;
        return -1;
    }

    private void resume(int was, float now, boolean turned) {
        int wanted = data.getInt(at + CURVE), had = old.getInt(was + CURVE);
        if (old.getInt(was + AT) == data.getInt(at + AT) && old.getInt(was + SIZE) == data.getInt(at + SIZE) && had >>> 24 == wanted >>> 24) {
            for (int w = START; w < FLAGS; w += 4) put(w, old.getInt(was + w));
            return;
        }
        if (!turned && (data.getInt(at + FLAGS) & SAME) != 0) {
            rest();
            return;
        }
        int curve = had & 15;
        float d = (had >>> 4 & 0xFFF) / 1000f, t = Math.max(0, now - old.getFloat(was + START)), k = Motion.done(curve, t, d);
        put(START, Float.floatToRawIntBits(now));
        put(CURVE, segment(wanted & 15, (wanted >>> 4 & 0xFFF) / 1000f, Math.round((had >>> 16 & 255) * (1 - k) + (had >>> 24) * k), wanted >>> 24));
        int push = data.getInt(at + MOVING);
        carry(was, AT, MOVE, MOVING, curve, t, d);
        carry(was, SIZE, GROW, GROWING, curve, t, d);
        if (push != 0) put(MOVING, pair((short) data.getInt(at + MOVING) + (short) push, (data.getInt(at + MOVING) >> 16) + (push >> 16)));
    }

    private void carry(int was, int target, int offset, int velocity, int curve, float t, float d) {
        int from = old.getInt(was + target), to = data.getInt(at + target), past = old.getInt(was + offset), rate = old.getInt(was + velocity);
        float x = Motion.offset(curve, t, d, (short) past / 8f, (short) rate), y = Motion.offset(curve, t, d, (past >> 16) / 8f, rate >> 16);
        put(offset, eighths(x + (short) from - (short) to, y + (from >> 16) - (to >> 16)));
        put(velocity, pair(Motion.speed(curve, t, d, (short) past / 8f, (short) rate), Motion.speed(curve, t, d, (past >> 16) / 8f, rate >> 16)));
    }

    private boolean leave(int i, float now) {
        int was = i * BYTES, had = old.getInt(was + CURVE), curve = had & 15;
        float t = Math.max(0, now - old.getFloat(was + START)), d = (had >>> 4 & 0xFFF) / 1000f, k = Motion.done(curve, t, d);
        boolean leaving = had >>> 24 == 0;
        if (leaving && t >= d || old.getInt(was + FLAGS) >= 0) return false;
        at = count * BYTES;
        data.put(at, old, was, BYTES);
        ids[count++] = oldIds[i];
        if (leaving) return true;
        put(START, Float.floatToRawIntBits(now));
        put(CURVE, segment(Motion.IN, Motion.length(Motion.IN), Math.round((had >>> 16 & 255) * (1 - k) + (had >>> 24) * k), 0));
        carry(was, AT, MOVE, MOVING, curve, t, d);
        carry(was, SIZE, GROW, GROWING, curve, t, d);
        return true;
    }

    private int target() { return data.getInt(at + CURVE) >>> 24; }

    private void rest() {
        put(START, 0).put(CURVE, target() << 24 | target() << 16).put(MOVE, 0).put(GROW, 0).put(MOVING, 0).put(GROWING, 0);
    }

    private void split() {
        regrouped = false;
        if (layer()) return;
        int middle = 0;
        while (middle < count && kind(middle * BYTES) != CHART) middle++;
        regroup(0, middle);
        if (middle < count) regroup(middle, middle + 1);
        if (middle < count) regroup(middle + 1, count);
        ByteBuffer sorted = old;
        long[] named = oldIds;
        old = data;
        oldIds = ids;
        data = sorted;
        ids = named;
        regrouped = true;
        layer();
    }

    private int page(int i) {
        int flags = data.getInt(i * BYTES + FLAGS);
        return (flags & 7) == GLYPH && (flags & FACE) == 0 ? flags >> 9 & 7 : -1;
    }

    private void regroup(int from, int to) {
        int[] sizes = new int[LAYERS];
        int most = 0, next = from;
        for (int i = from; i < to; i++) if (page(i) >= 0 && ++sizes[page(i)] > sizes[most]) most = page(i);
        for (int group = -1; group < LAYERS; group++) for (int i = from; i < to; i++) {
            int page = page(i);
            if (group < 0 ? page >= 0 && page != most : page != group || page == most) continue;
            old.put(next * BYTES, data, i * BYTES, BYTES);
            oldIds[next] = ids[i];
            moved[i] = next++;
        }
    }

    private boolean layer() {
        layers = chart = 0;
        crowded = false;
        int current = -1;
        for (int i = 0; i < count; i++) {
            if (kind(i * BYTES) == CHART) {
                if (layers == LAYERS) {
                    layers = 0;
                    return !(crowded = true);
                }
                first[layers] = i;
                pair[layers++] = 0;
                chart = layers;
                current = CHART_ENDED;
                continue;
            }
            int wanted = page(i);
            if (i > 0 && current != CHART_ENDED && (wanted < 0 || current < 0 || wanted == current)) {
                if (wanted >= 0) pair[layers - 1] = current = wanted;
                continue;
            }
            if (layers == LAYERS) {
                layers = 0;
                return !(crowded = true);
            }
            first[layers] = i;
            pair[layers++] = Math.max(0, current = wanted);
        }
        first[layers] = count;
        return true;
    }

    public float shift(int quad, float now, boolean down) {
        int i = (regrouped ? moved[quad] : quad) * BYTES, had = data.getInt(i + CURVE), away = data.getInt(i + MOVE), rate = data.getInt(i + MOVING);
        float t = Math.max(0, now - data.getFloat(i + START)), d = (had >>> 4 & 0xFFF) / 1000f;
        return Motion.offset(had & 15, t, d, (down ? away >> 16 : (short) away) / 8f, down ? rate >> 16 : (short) rate);
    }

    public int kind(int bytes) { return data.getInt(bytes + FLAGS) & 7; }
    public int flags(int quad) { return data.getInt(quad * BYTES + FLAGS); }
    public int unit(int quad, int dot) { return (flags(quad) >> 23 & 31) == 0 ? dot : flags(quad) >> 23 & 31; }
    public int color(int quad, int slot) { return data.getInt(quad * BYTES + FILL + slot * 4); }
    public boolean visible(int quad) { return data.getInt(quad * BYTES + CURVE) >>> 24 > 0; }
    public float factor(int quad) { return (short) data.getInt(quad * BYTES + EXTRA) / 16384f; }
    public int left(int quad) { return (short) data.getInt(quad * BYTES + AT); }
    public int top(int quad) { return data.getInt(quad * BYTES + AT) >> 16; }
    public int width(int quad) { return (short) data.getInt(quad * BYTES + SIZE); }
    public int height(int quad) { return data.getInt(quad * BYTES + SIZE) >> 16; }
    public int clip(int quad, int side) { return data.getInt(quad * BYTES + CLIP + side / 2 * 4) >>> side % 2 * 16 & 0xFFFF; }
    public long id(int quad) { return ids[quad]; }

    private Quads put(int offset, int value) { data.putInt(at + offset, value); return this; }
    private Quads flag(int bits) { return put(FLAGS, data.getInt(at + FLAGS) | bits); }
    private static int segment(int curve, float seconds, int from, int to) { return curve | Math.round(seconds * 1000) << 4 | from << 16 | to << 24; }
    static int pair(float a, float b) { return Math.round(a) & 0xFFFF | Math.round(b) << 16; }
    private static int eighths(float a, float b) { return pair(Math.clamp(a * 8, -32767, 32767), Math.clamp(b * 8, -32767, 32767)); }
}
