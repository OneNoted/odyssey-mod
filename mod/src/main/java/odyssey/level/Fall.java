package odyssey.level;

import java.nio.ByteBuffer;
import odyssey.hud.Spot;

public final class Fall {
    static final int COMETS = 14, BARS = 3;
    public static final int SIZE = (7 + COMETS * 3 + BARS * 2) * 16;
    static final float LINGERS = 1.4f, OPENS = .5f, LEAVES = .6f;
    private static final float DENSE = .57f, DEEP = .56f, WIDE = .46f, TALL = .3f, ICON = 18;
    private final float[] comets = new float[COMETS * 12], bars = new float[BARS * 8];
    private int flying, filled, wide, tall, dot = 1;
    private float left, top, right, bottom, seen, step = 4, x, y, west, east, north, south;
    private Spot spot;
    private boolean contrast;

    public boolean isEmpty() { return seen <= 0; }
    float seen() { return seen; }

    void clear() { seen = 0; }

    void open(boolean wanted, float passed, boolean still) { seen = still ? wanted ? 1 : 0 : Math.clamp(seen + (wanted ? passed / OPENS : -passed / LEAVES), 0, 1); }
    private float come() { return 1 - (1 - seen) * (1 - seen) * (1 - seen); }

    void around(Spot spot, int wide, int tall, int left, int top, int right, int bottom, float near, boolean contrast) {
        boolean fresh = this.spot == null || this.spot.across() != spot.across() || this.spot.up() != spot.up() || seen < .1f;
        this.spot = spot;
        this.wide = wide;
        this.tall = tall;
        this.contrast = contrast;
        flying = filled = 0;
        if (right <= left) return;
        this.left = fresh ? left : this.left + (left - this.left) * near;
        this.top = fresh ? top : this.top + (top - this.top) * near;
        this.right = fresh ? right : this.right + (right - this.right) * near;
        this.bottom = fresh ? bottom : this.bottom + (bottom - this.bottom) * near;
        hang();
    }

    private boolean beside() { return spot.across() != 1 && Math.min(top, tall - bottom) > tall * .2f; }

    private void hang() {
        boolean low = spot.up(), first = spot.across() == 0;
        float screen = Math.min(wide, tall * 16 / 9f), from = first ? left : wide - right;
        x = first ? 0 : wide;
        west = east = Math.max((first ? right + ICON / 2 : wide - left - ICON) / DENSE, screen * WIDE);
        if (beside()) {
            y = (top + bottom) / 2;
            north = south = Math.max((bottom - top) / 2 / DEEP, tall * TALL * .8f);
        } else {
            y = low ? tall : 0;
            float deep = low ? tall - top : bottom;
            float many = Math.clamp((deep / tall - .16f) / .2f, 0, 1);
            north = south = Math.max(deep / (DEEP + .01f * many), tall * TALL);
            west = east *= 1 + .06f * many;
        }
        if (spot.across() != 1 && from <= wide * .15f) return;
        x = (left + right) / 2;
        west = east = Math.max((right - left + ICON / 2) / 2 / DENSE, screen * WIDE * .6f);
    }

    private void sag(float born, float much) {
        float more = 1 + much * (float) (Math.exp(-born * 5) * Math.sin(born * 15));
        north *= more;
        south *= more;
        west *= 1 + (more - 1) * .5f;
        east *= 1 + (more - 1) * .5f;
    }

    int[] crystal(float tipX, float tipY, int which, float born, float flight, float force) {
        if (flying == COMETS) return null;
        if (born > 0 && force > .5f) sag(born, .17f);
        float spread = (which * .618f + .35f) % 1, way = spot.across() == 0 ? 1 : -1, reach = spot.across() == 1 ? west * (1.3f * spread - .65f) : west * (.05f + .62f * spread) * way, startX = (spot.across() == 1 ? tipX : x) + reach;
        float startY = beside() ? tipY - tall * .22f : spot.up() ? tall + 8 : -8, overX = startX - (startX - tipX) * .15f, overY = beside() ? tipY - tall * .1f : Math.abs((spot.up() ? tall : 0) - tall * (.07f + .03f * (which % 3)));
        put(comets, flying++ * 12, startX, startY, overX, overY, tipX, tipY, born, flight, force, 1, 0, 0);
        float u = (float) Math.pow(Math.clamp(1 + born / flight, 0, 1), 1.9), v = 1 - u;
        return new int[] {(int) Math.floor(v * v * startX + 2 * u * v * overX + u * u * tipX), (int) Math.floor(v * v * startY + 2 * u * v * overY + u * u * tipY)};
    }

    void comet(float tipX, float tipY, float born, float flight, float force) {
        if (flying == COMETS) return;
        if (born > 0) sag(born, force > 1.2f ? .19f : .11f * force);
        float from = spot.across() == 0 ? 1 : -1, edge = spot.up() ? 1 : -1, high = tall;
        float startX = Math.clamp(tipX + from * high * .55f, 0, wide), startY = beside() ? tipY + edge * high * .5f : spot.up() ? tall * 1.06f : -tall * .06f;
        put(comets, flying++ * 12, startX, startY, tipX + (startX - tipX) * .82f, tipY - edge * high * .125f, tipX, tipY, born, flight, force, 0, 0, 0);
    }

    void bar(float x, float y, float w, float h, float from, float to, float born, float seen) {
        if (filled < BARS) put(bars, filled++ * 8, x, y, x + w, y + h, from, to, born, seen);
    }

    private static void put(float[] all, int at, float... values) { System.arraycopy(values, 0, all, at, values.length); }

    public void write(ByteBuffer out, int width, int height, int dot, float now, int main, int accent) {
        this.dot = dot;
        out.clear().putFloat(width).putFloat(height).putFloat(dot).putFloat(now);
        out.putFloat(x * dot).putFloat(y * dot).putFloat(come()).putFloat(flying);
        out.putFloat(west * dot).putFloat(east * dot).putFloat(north * dot).putFloat(south * dot);
        color(out, main).putFloat(filled);
        color(out, accent).putFloat(step);
        out.putFloat((left + (spot.across() == 2 ? 27 : 3)) * dot).putFloat((top + 5) * dot).putFloat((right - 3) * dot).putFloat((bottom - 6) * dot);
        out.putFloat(contrast ? 1 : 0).putFloat(0).putFloat(0).putFloat(0);
        for (int i = 0; i < comets.length; i++) out.putFloat(i % 12 < 6 ? comets[i] * dot : comets[i]);
        for (int i = 0; i < bars.length; i++) out.putFloat(i % 8 < 4 ? bars[i] * dot : bars[i]);
        out.flip();
    }

    private static ByteBuffer color(ByteBuffer out, int rgb) { return out.putFloat((rgb >> 16 & 255) / 255f).putFloat((rgb >> 8 & 255) / 255f).putFloat((rgb & 255) / 255f); }

    int flying() { return flying; }
    float[] comet(int i) { return java.util.Arrays.copyOfRange(comets, i * 12, i * 12 + 10); }
    float[] bar(int i) { return java.util.Arrays.copyOfRange(bars, i * 8, i * 8 + 8); }

    public void step(int step) { this.step = step; }
    public int step() { return (int) step; }

    public int[] area(int width, int height) {
        float l = x - west, r = x + east, t = y - north, b = y + south;
        for (int i = 0; i < flying; i++) {
            float glow = tall * (comets[i * 12 + 8] > .5f ? .3f : .1f);
            float tipX = comets[i * 12 + 4], tipY = comets[i * 12 + 5];
            l = Math.min(l, tipX - glow);
            r = Math.max(r, tipX + glow);
            t = Math.min(t, tipY - glow);
            b = Math.max(b, tipY + glow);
            for (int k = 0; k < 4; k += 2) {
                l = Math.min(l, comets[i * 12 + k] - glow / 3);
                r = Math.max(r, comets[i * 12 + k] + glow / 3);
                b = Math.max(b, comets[i * 12 + k + 1] + glow / 3);
                t = Math.min(t, comets[i * 12 + k + 1] - glow / 3);
            }
        }
        int x0 = Math.clamp((int) (l * dot), 0, width), y0 = Math.clamp((int) (t * dot), 0, height);
        return new int[] {x0, y0, Math.clamp((int) Math.ceil(r * dot), x0, width) - x0, Math.clamp((int) Math.ceil(b * dot), y0, height) - y0};
    }
}
