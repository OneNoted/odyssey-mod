package odyssey.level;

import java.nio.ByteBuffer;
import java.util.Locale;

public final class Show {
    public static final int NOW = 32, LOOK = 7 * 16 + 40 * 16 + 106 * 16, SHELF_WIDTH = 1100, SHELF_HEIGHT = 512;
    public static final int NUMBER_TOP = -7;
    static final int RADIUS = 34, NUMBER = 2 * Shard.HALF + 10;
    private static final float[] GROWN = {1.30f, 1.25f, 1, 1.35f, 1.40f, 1.75f};
    private static final float IGNITES = .95f, FADE = .2f, EDGE = .2f;
    private static final int WARM = 0xA870FF;
    public final int amount;
    private final int tier;
    private final boolean still;
    private int width, height, dot, wide;
    private float middle, down, shift;

    private Show(int tier, int amount, boolean still) {
        this.tier = tier;
        this.amount = amount;
        this.still = still;
    }

    public static Show level(int level, boolean still) { return new Show(tier(level), level, still); }
    public static Show shards(int amount, boolean still) { return new Show(-1, amount, still); }
    public static int tier(int level) { return Math.clamp(level / 10, 0, 5); }

    public boolean still() { return still; }
    public boolean grand() { return !body() || great(amount); }
    static boolean great(int level) { return level == 1 || level % 10 == 0; }
    public boolean body() { return tier >= 0; }
    public int sideWidth() { return body() ? 274 : 440; }
    public int sideHeight() { return body() ? 274 : 256; }
    public int dot() { return dot; }

    public String text() { return body() ? "Level " + amount : text(amount); }
    public static String text(int shards) { return String.format(Locale.ROOT, "+%,d", shards); }
    public Show measure(int wide) {
        this.wide = wide;
        return this;
    }

    public void size(int width, int height) {
        int shrink = shrink(height);
        this.width = width;
        this.height = height;
        dot = Math.max(1, Math.round(height / 360f / shrink)) * shrink;
        middle = width / 2;
        shift = body() ? 0 : (Math.floorDiv(width - group() * dot, 2) - middle) / dot + Shard.HALF;
        down = body() ? Math.round(height * .2315f / dot) * dot : 38.5f * dot;
    }

    private int group() { return NUMBER + 2 * wide - 1; }
    public float words() { return shift - Shard.HALF + NUMBER; }

    public static int shrink(int height) { return (height + 1079) / 1080; }
    public static int step(boolean light, int shrink) { return light ? Math.max(4, 8 / shrink) : 4; }

    private float hold() { return body() ? 6 : 3.5f; }
    public float length() { return still ? hold() - 1 : hold() + .9f; }
    public float clock(float t) { return !still ? t : body() ? 5 : 2.6f; }
    private float fade(float t) { return still ? unit(Math.min(t, length() - t) / FADE) : 1; }
    private float leaving(float t) { return still ? 0 : unit((t - hold()) / .9f); }
    private static float unit(float x) { return Math.clamp(x, 0, 1); }
    private static float smooth(float x) { return x * x * (3 - 2 * x); }

    public float words(float t) {
        float in = body() ? unit((clock(t) - 1.35f) / .3f) : count(t) > 0 ? 1 : 0;
        return fade(t) * in * (still ? 1 : body() ? 1 - unit((t - hold() + .1f) / .3f) : 1 - gone(t));
    }

    private float gone(float t) { return still || body() ? 0 : unit((t - hold() + .1f) / .35f); }
    public int landed(float t) { return body() ? 0 : Shard.landed(clock(t)); }
    public int count(float t) { return (int) ((long) amount * landed(t) / Shard.PIECES); }
    public boolean gathers(float before, float t) { return !still && body() && before < .15f && t >= .15f; }
    public boolean ignites(float before, float t) { return still ? before < 0 && t >= 0 : passes(before, t, body() ? IGNITES : Shard.DONE); }
    private static boolean passes(float before, float t, float at) { return before < at && t >= at; }

    public float radius(float t) {
        float born = clock(t) - IGNITES, shut = smooth(unit(smooth(leaving(t)) / .5f));
        return !body() || born <= 0 ? 0 : RADIUS * GROWN[tier] * ((.12f + .88f * ignite(born)) * (1 - shut) + .001f);
    }

    private static float ignite(float t) {
        double wide = 22, damp = .5, d = wide * Math.sqrt(1 - damp * damp);
        return (float) (1 - Math.exp(-damp * wide * t) * (Math.cos(d * t) + damp * wide / d * Math.sin(d * t)));
    }

    public float x(float yaw, float zoom) { return moved(middle, -yaw, zoom, width); }
    public float y(float pitch, float zoom) { return moved(down, -pitch, zoom, height); }

    private float moved(float from, float turn, float zoom, int room) {
        float far = (float) Math.tan(Math.toRadians(Math.clamp(turn, -80, 80))) * height / 2 * zoom;
        return Math.clamp(from + Math.round(far), Math.min(room * EDGE, from), room * (1 - EDGE));
    }

    public void now(ByteBuffer out, float t, float yaw, float pitch, float zoom, int shrink) {
        out.clear().putFloat(clock(t)).putFloat(smooth(leaving(t))).putFloat(body() ? 0 : Shard.heat(clock(t)) * (1 - leaving(t))).putFloat(radius(t));
        out.putFloat(x(yaw, zoom) / shrink).putFloat(y(pitch, zoom) / shrink).putFloat(fade(t)).putFloat(gone(t)).flip();
    }

    public void look(ByteBuffer out, int main, int accent, boolean indoors, int step, int shrink) {
        out.clear().putFloat(width / shrink).putFloat(height / shrink).putFloat(dot / shrink).putFloat(step);
        out.putFloat(body() ? .30f : .13f).putFloat(body() ? .66f : .36f).putFloat(RADIUS).putFloat(body() ? 1 : 0);
        out.putFloat(Shard.DONE).putFloat(indoors ? 1 : 0).putFloat(Math.max(0, tier)).putFloat(0);
        color(color(color(out, main, shift), accent, 0), WARM, 0);
        out.putFloat(sideWidth()).putFloat(sideHeight()).putFloat(1).putFloat(shrink);
        Shard.describe(out);
        out.position(LOOK).flip();
    }

    static ByteBuffer color(ByteBuffer out, int rgb, float last) { return out.putFloat((rgb >> 16 & 255) / 255f).putFloat((rgb >> 8 & 255) / 255f).putFloat((rgb & 255) / 255f).putFloat(last); }
}
