package odyssey.level;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import odyssey.hud.Box;

public final class Show {
    public static final int NOW = 32, LOOK = 5 * 16, SHELF_WIDTH = 1100, SHELF_HEIGHT = 512;
    public static final int WORDS = 46;
    private static final float IGNITES = .95f, HOLD = 7.5f, PAYS = 2.1f, PAID = 1.3f, FIRST = 1.5f, EACH = .42f, FADE = .2f, CLOSES = .4f;
    static final float WIDE = .57f, DEEP = .80f, ACROSS = 2.3f, DOWN = 2.1f, INSIDE = .7f;
    private static final int STRIPS = 12, BURSTS = 9, CLINKS = 7;
    public final int amount, coins;
    private final int tier;
    private final boolean still;
    private int width, height, dot;
    private float middle, down;

    private Show(int tier, int amount, int coins, boolean still) {
        this.tier = tier;
        this.amount = amount;
        this.coins = coins;
        this.still = still;
    }

    public static Show level(int level, boolean still) { return level(level, 0, still); }
    public static Show level(int level, int coins, boolean still) { return new Show(tier(level), level, coins, still); }
    public static int tier(int level) { return Math.clamp(level / 10, 0, 5); }

    public boolean still() { return still; }
    public boolean grand() { return great(amount); }
    static boolean great(int level) { return level == 1 || level % 10 == 0; }
    public int dot() { return dot; }

    public String text() { return "Level " + amount; }
    public void size(int width, int height) {
        int shrink = shrink(height);
        this.width = width;
        this.height = height;
        dot = Math.max(1, Math.round(height / 360f / shrink)) * shrink;
        middle = width / 2;
        down = Math.round(height * .2f / dot) * dot;
    }

    public static int shrink(int height) { return (height + 1079) / 1080; }
    public static int step(boolean light, int shrink) { return light ? Math.max(4, 8 / shrink) : 4; }

    public float length() { return still ? HOLD - 1 : HOLD + .9f; }
    public float clock(float t) { return still ? 5 : t; }
    private float fade(float t) { return still ? unit(Math.min(t, length() - t) / FADE) : 1; }
    private float leaving(float t) { return still ? 0 : unit((t - HOLD) / .9f); }
    private static float unit(float x) { return Math.clamp(x, 0, 1); }
    private static float smooth(float x) { return x * x * (3 - 2 * x); }

    public float words(float t) { return fade(t) * unit((clock(t) - 1.35f) / .3f) * (still ? 1 : 1 - unit((t - HOLD + .1f) / .3f)); }
    public boolean gathers(float before, float t) { return !still && before < .15f && t >= .15f; }
    public boolean ignites(float before, float t) { return still ? before < 0 && t >= 0 : passes(before, t, IGNITES); }
    public float counts(float t) { return still ? 1 : unit((t - PAYS) / .2f); }
    public int paid(float t) { return Math.round(coins * (still ? 1 : 1 - (float) Math.pow(1 - unit((t - PAYS) / PAID), 2))); }
    public int clink(float before, float t) { return coins == 0 || still ? 0 : passed(before, t, PAYS + PAID / CLINKS, PAID / CLINKS, CLINKS); }
    public boolean last(int clink) { return clink == CLINKS; }
    public boolean bursts(float before, float t) { return !still && passed(before, t, FIRST, EACH, BURSTS) > 0; }

    private static int passed(float before, float t, float first, float each, int many) {
        for (int i = many; i > 0; i--) if (passes(before, t, first + each * (i - 1))) return i;
        return 0;
    }

    private static boolean passes(float before, float t, float at) { return before < at && t >= at; }

    public List<Box> night(float t) {
        if (t >= (still ? length() : HOLD + CLOSES)) return List.of();
        List<Box> out = new ArrayList<>();
        float reach = INSIDE * DEEP * height;
        for (int i = 0; i < STRIPS; i++) {
            int top = Math.round(reach * i / STRIPS), bottom = Math.round(reach * (i + 1) / STRIPS);
            int half = (int) (width * WIDE * Math.pow(Math.pow(INSIDE, ACROSS) - Math.pow(INSIDE * (i + .5) / STRIPS, DOWN), 1 / ACROSS));
            if (half > 0) out.add(new Box(width / 2 - half, top, half * 2, bottom - top));
        }
        return out;
    }

    public float scale(float t) {
        float born = clock(t) - IGNITES, grown = (.12f + .88f * ignite(born)) * (1 - smooth(unit(smooth(leaving(t)) / .5f)));
        return born <= 0 ? 0 : Math.abs(grown - 1) < .004f ? 1 : Math.max(grown, .01f);
    }

    private static float ignite(float t) {
        double wide = 22, damp = .5, d = wide * Math.sqrt(1 - damp * damp);
        return (float) (1 - Math.exp(-damp * wide * t) * (Math.cos(d * t) + damp * wide / d * Math.sin(d * t)));
    }

    public float x() { return middle; }
    public int left(int wide) { return Math.round(middle) - (wide - 1) * dot; }
    public float y() { return down; }

    public void now(ByteBuffer out, float t, int shrink) {
        out.clear().putFloat(clock(t)).putFloat(smooth(leaving(t))).putFloat(fade(t)).putFloat(scale(t));
        out.putFloat(middle / shrink).putFloat(down / shrink).putFloat(0).putFloat(0).flip();
    }

    public void look(ByteBuffer out, int main, int accent, int step, int shrink) {
        out.clear().putFloat(width / shrink).putFloat(height / shrink).putFloat(dot / shrink).putFloat(step);
        out.putFloat(tier).putFloat(0).putFloat(IGNITES).putFloat(0);
        out.putFloat(Peaks.SIDE).putFloat(Peaks.HIGHEST).putFloat(shrink).putFloat(0);
        color(color(out, main), accent).flip();
    }

    static ByteBuffer color(ByteBuffer out, int rgb) { return out.putFloat((rgb >> 16 & 255) / 255f).putFloat((rgb >> 8 & 255) / 255f).putFloat((rgb & 255) / 255f).putFloat(0); }
}
