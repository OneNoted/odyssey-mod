package odyssey.level;

import static odyssey.ui.Color.alpha;
import static odyssey.ui.Color.mix;

import java.util.Arrays;

public final class Comet {
    static final float FLIGHT = .56f, RING = .26f, COOL = .3f, SPARKS = .75f;
    private static final int ROOM = 176, INK = Tint.LOWER, WHITE = Tint.WHITE;
    private static final float[] STEPS = {.10f, .22f, .38f, .56f, .76f};
    private final float[] field = new float[ROOM * ROOM];
    private final int[] ramp = new int[STEPS.length], head = new int[ROOM * ROOM];
    private final int main, accent;
    private float sx, sy, cx, cy, tx, ty, length;
    private int left, top;

    public Comet(int main, int accent) {
        this.main = main;
        this.accent = accent;
    }

    private void path(float fromX, float fromY, float toX, float toY) {
        sx = fromX;
        sy = fromY;
        tx = toX;
        ty = toY;
        cx = sx + (tx - sx) * .72f;
        cy = sy + (ty - sy) * .16f;
        length = (float) (Math.hypot(cx - sx, cy - sy) + Math.hypot(tx - cx, ty - cy));
    }

    private float x(float u) { return (1 - u) * (1 - u) * sx + 2 * u * (1 - u) * cx + u * u * tx; }
    private float y(float u) { return (1 - u) * (1 - u) * sy + 2 * u * (1 - u) * cy + u * u * ty; }

    public void fly(Dots out, float fromX, float fromY, float toX, float toY, float time, int tier, float power) {
        if (time < 0 || time >= FLIGHT) return;
        path(fromX, fromY, toX, toY);
        float t = time / FLIGHT, u = (float) Math.pow(t, 1.75), grown = Math.min(1, .3f + t * 2.2f);
        float radius = (2.5f + .62f * power + (tier > 0 ? .5f : 0)) * grown, tail = Math.min(u, (38 + 12 * power) * Math.min(1, t * 2.4f) / length);
        float hx = x(u), hy = y(u);
        left = Math.round(hx) - ROOM / 2;
        top = Math.round(hy) - ROOM / 2;
        Arrays.fill(field, 0);
        Arrays.fill(head, 0);
        int steps = Math.max(1, (int) (tail * length / .6f));
        for (int i = 0; i <= steps; i++) {
            float back = i / (float) steps, at = u - tail * back, px = x(at), py = y(at), nx = y(at + .004f) - y(at - .004f), ny = x(at - .004f) - x(at + .004f), n = Math.max(1e-4f, (float) Math.hypot(nx, ny));
            float wide = radius * (float) Math.pow(1 - back, .75) * 1.05f + .5f, strong = (float) Math.pow(1 - back, 1.35);
            for (float off = -wide; off <= wide; off += .6f) {
                float share = off / wide, streak = .45f + .75f * noise(share * 2.6f + 20, back * tail * length * .11f - time * 16);
                put(px + nx / n * off, py + ny / n * off, strong * streak * (1 - share * share) * 1.3f);
            }
        }
        int halo = Math.round(radius * 2.1f);
        for (int y = -halo; y <= halo; y++) for (int x = -halo; x <= halo; x++) put(hx + x, hy + y, .8f * (1 - (float) Math.hypot(x, y) / halo));
        for (int seed = 0; seed < 10 + 5 * power; seed++) {
            float born = .14f + chance(seed, 1) * .76f, age = u - born;
            if (age < tail * .3f || age > tail + .16f) continue;
            float drift = (chance(seed, 2) - .5f) * 18 * age * 3;
            put(x(born) + drift, y(born) + 27 * age * age + drift * .4f, (int) (time * 24 + seed) % 4 == 0 ? .3f : .62f);
        }
        head(tier, hx, hy, radius, time);
        flush(out, tier);
    }

    public void hit(Dots out, float from, float to, float y, float time, int tier, float power, int tone) {
        if (time < 0 || time > SPARKS) return;
        float end = pushed(from, to, time);
        path(end, y, end + 1, y);
        left = Math.round(end) - ROOM / 2;
        top = Math.round(y) - ROOM / 2;
        Arrays.fill(field, 0);
        Arrays.fill(head, 0);
        if (time < RING) {
            float t = time / RING, open = 1 - (1 - t) * (1 - t), wide = 2 + (7 + 2 * power) * open;
            for (int i = 0, all = (int) (wide * 7); i < all; i++) {
                double turn = i * 2 * Math.PI / all;
                for (float rim = 0; rim < 1.8f * (1 - t); rim += .8f) put(end + (float) Math.cos(turn) * (wide - rim), y + (float) Math.sin(turn) * (wide - rim) * .8f, .95f - .7f * t);
            }
        }
        if (time < COOL) star(end, y, (1 - time / COOL) * (.7f + .15f * power));
        flush(out, tier);
        for (int pass = 0; pass < 2; pass++) for (int seed = 0; seed < 12 + 7 * power; seed++) spark(out, seed, from, to, y, time, power, tone, pass == 0);
    }

    static float pushed(float from, float to, float time) {
        float part = Math.clamp(time / COOL, 0, 1);
        return from + (to - from) * (1 - (1 - part) * (1 - part) * (1 - part));
    }

    private void spark(Dots out, int seed, float from, float to, float y, float time, float power, int tone, boolean rim) {
        float born = chance(seed, 8) * chance(seed, 9) * .16f, life = .34f + .25f * chance(seed, 5), age = time - born;
        if (age < 0 || age > life) return;
        double turn = Math.PI * (1.02 + .8 * chance(seed, 6));
        float speed = (42 + 75 * chance(seed, 7)) * (.8f + .12f * power), left = 1 - age / life;
        int x = Math.round(pushed(from, to, born) + (float) Math.cos(turn) * speed * age), top = Math.round(y + (float) Math.sin(turn) * speed * .85f * age + 195 * age * age), size = left > .45f && seed % 3 == 0 ? 2 : 1;
        if (rim && left < .35f) return;
        if (rim) {
            out.add(x - 1, top - 1, size + 2, size + 2, alpha(INK, .5));
            return;
        }
        int cooled = seed % 2 == 0 ? Tint.SPARK : tone;
        out.add(x, top, size, size, left > .7f ? WHITE : left > .35f ? mix(cooled, WHITE, .35) : cooled);
    }

    private void star(float x, float y, float strong) {
        int arm = Math.round(1 + 5 * strong);
        for (int i = -arm; i <= arm; i++) {
            float light = strong * (1 - Math.abs(i) / (arm + 1f)) * 1.1f;
            put(x + i, y, light);
            put(x, y + i, light);
        }
    }

    private void head(int tier, float hx, float hy, float radius, float time) {
        int reach = (int) Math.ceil(radius * (tier == 5 ? 2.4f : tier == 4 ? 2.8f : 1.6f));
        for (int y = -reach; y <= reach; y++) for (int x = -reach; x <= reach; x++) {
            float r = (float) Math.hypot(x, y) / radius;
            int color = switch (tier) {
                case 5 -> hole(x / radius, y / radius, r);
                case 4 -> neutron(x, y, r, radius, time);
                case 3 -> r < .82f ? INK : r < 1.2f ? WHITE : 0;
                case 2 -> r > 1 ? 0 : shade(x, y, r, radius, .16f * (noise(x * .9f + 7, y * .9f) - .5f));
                case 1 -> r > 1 ? 0 : noise(x * .8f + 40, y * .8f + time * 2) > .57f ? WHITE : mix(INK, main, .45);
                default -> r < .62f ? WHITE : r < 1 ? accent : 0;
            };
            if (color != 0) ink(hx + x, hy + y, color);
        }
    }

    private int shade(int x, int y, float r, float radius, float rough) {
        float lit = (x * .55f - y * .6f) / radius * .5f + .5f + rough;
        return lit > .68f ? WHITE : lit > .42f ? accent : mix(main, INK, .45);
    }

    private int hole(float x, float y, float r) {
        float across = x * .94f + y * .34f, up = y * .94f - x * .34f, disc = (float) Math.hypot(across / 2.2f, up / .5f);
        if (disc < 1 && disc > .45f && up > -.05f) return disc > .84f ? Tint.FLARE : WHITE;
        if (r < .78f) return INK;
        if (r < 1.12f) return WHITE;
        return disc < 1 ? disc > .84f ? Tint.FLARE : accent : 0;
    }

    private int neutron(int x, int y, float r, float radius, float time) {
        if (r < .72f) return WHITE;
        if (r < .98f) return accent;
        double turn = time * 15 + .7;
        float across = (float) Math.abs(x * Math.sin(turn) - y * Math.cos(turn));
        return across < .6f && r < 2.7f ? r < 1.7f ? WHITE : accent : 0;
    }

    private void put(float x, float y, float strong) {
        int column = Math.round(x) - left, row = Math.round(y) - top;
        if (column < 0 || row < 0 || column >= ROOM || row >= ROOM) return;
        int at = row * ROOM + column;
        if (strong > field[at]) field[at] = strong;
    }

    private void ink(float x, float y, int color) {
        int column = Math.round(x) - left, row = Math.round(y) - top;
        if (column >= 0 && row >= 0 && column < ROOM && row < ROOM) head[row * ROOM + column] = color;
    }

    private void flush(Dots out, int tier) {
        int base = tier == 5 ? mix(main, Tint.FLARE, .7) : tier == 1 ? mix(main, Tint.FLARE, .3) : main;
        ramp[0] = alpha(mix(INK, base, .35), .34);
        ramp[1] = alpha(mix(base, INK, .3), .72);
        ramp[2] = alpha(mix(base, Tint.FLARE, .3), .92);
        ramp[3] = alpha(mix(base, accent, .8), .95);
        ramp[4] = WHITE;
        for (int row = 0; row < ROOM; row++) {
            int from = 0, held = 0;
            for (int column = 0; column <= ROOM; column++) {
                int color = column == ROOM ? 0 : color(row * ROOM + column);
                if (color == held) continue;
                if (held != 0) out.add(left + from, top + row, column - from, 1, held);
                held = color;
                from = column;
            }
        }
    }

    private int color(int at) {
        if (head[at] != 0) return head[at];
        int step = -1;
        while (step + 1 < STEPS.length && field[at] >= STEPS[step + 1]) step++;
        return step < 0 ? 0 : ramp[step];
    }

    static float chance(int seed, int salt) {
        int bits = (seed * 0x9E3779B1 ^ salt * 0x85EBCA6B) * 0xC2B2AE35;
        return ((bits ^ bits >>> 15) & 0xFFFF) / 65535f;
    }

    private static float noise(float x, float y) {
        int column = (int) Math.floor(x), row = (int) Math.floor(y);
        float u = x - column, v = y - row;
        u = u * u * (3 - 2 * u);
        v = v * v * (3 - 2 * v);
        float upper = chance(column, row) * (1 - u) + chance(column + 1, row) * u, lower = chance(column, row + 1) * (1 - u) + chance(column + 1, row + 1) * u;
        return upper * (1 - v) + lower * v;
    }
}
