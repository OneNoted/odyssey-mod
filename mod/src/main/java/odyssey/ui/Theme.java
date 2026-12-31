package odyssey.ui;

import java.util.HashMap;
import java.util.Map;

public final class Theme {
    public static final int TEXT = 0xFFFFFFFF, WHITE = 0xFFFFFFFF, DANGER = 0xFFFF5A4D, BAD = 0xFFFF2E43, SHARD = 0xFFC9B4FF;

    record Slot(int top, int low, int lit, int rim, int hot) {}

    public final int a, b, ink, deep, panel, raised, lit, trim, trimLit, soft, quiet, bar;
    public final boolean contrast;
    public final int main, accent;
    private final int[] icon = new int[Hue.values().length];
    private final Map<Integer, Slot> slots = new HashMap<>();

    public Theme(int main, int accent, boolean contrast) {
        this.contrast = contrast;
        this.main = main;
        this.accent = accent;
        double[] lch = Color.lch(main), far = Color.lch(accent);
        double hue = lch[2], cool = Math.min(1, lch[1] / .16) * .007;
        ink = Color.rgb(.045, cool * .5, hue);
        deep = contrast ? ink : Color.rgb(.10, cool, hue);
        panel = contrast ? ink : Color.rgb(.16, cool, hue);
        raised = contrast ? ink : Color.rgb(.20, cool, hue);
        lit = Color.rgb(.30, cool, hue);
        trim = contrast ? TEXT : Color.rgb(.33, cool, hue);
        trimLit = contrast ? TEXT : Color.rgb(.60, cool, hue);
        soft = contrast ? TEXT : Color.rgb(.88, cool * .5, hue);
        quiet = contrast ? TEXT : Color.rgb(.71, cool * .5, hue);
        a = readable(lch[1] < .03 ? main : Color.rgb(Math.min(lch[0], .60), Math.max(lch[1], .235), hue));
        b = readable(Color.rgb(Math.min(far[0], .80), Math.max(far[1], .13), far[1] < .015 ? hue : far[2]));
        bar = contrast ? TEXT : a;
        for (Hue one : Hue.values()) icon[one.ordinal()] = contrast ? TEXT : one == Hue.MAIN ? soft : readable(one.color);
    }

    public int icon(Hue hue) { return icon[hue.ordinal()]; }
    public int high(boolean done) { return done ? icon(Icon.TICK.hue) : b; }
    public int low(boolean done) { return done ? Color.mix(high(true), ink, .4) : a; }

    Slot slot(int tint) {
        return slots.computeIfAbsent(tint, color -> {
            double[] lch = Color.lch(color);
            double chroma = Math.min(lch[1] * 1.15, .24), hue = lch[2];
            return new Slot(Color.rgb(.09, .1 * chroma, hue), Color.rgb(.17, .42 * chroma, hue), Color.rgb(.27, .55 * chroma, hue), Color.rgb(contrast ? .75 : .28, .6 * chroma, hue), contrast ? WHITE : Color.rgb(.74, .9 * chroma, hue));
        });
    }

    private int readable(int color) { return readable(color, ink); }

    public static int readable(int color, int ink) {
        double[] lch = Color.lch(color);
        int out = color;
        for (int i = 0; i < 60 && Color.contrast(out, ink) < 5; i++) out = Color.rgb(lch[0] += .012, lch[1], lch[2]);
        return out;
    }
}
