package odyssey.ui;

import java.util.HashMap;
import java.util.Map;

public final class Theme {
    public static final int TEXT = 0xFFFFFFFF, WHITE = 0xFFFFFFFF, DANGER = 0xFFFF5A4D, BAD = 0xFFFF2E43, ALARM = solid(BAD);

    record Slot(int top, int low, int lit, int rim, int hot) {}

    public final int a, b, ink, soft, quiet, bare, faint, dusk, night, glow, key, face, track, line, panelled, picked, touched, corner;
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
        soft = contrast ? TEXT : Color.rgb(.89, .02 * Math.min(1, lch[1] / .16), hue + .24);
        quiet = contrast ? TEXT : Color.rgb(.70, .035 * Math.min(1, lch[1] / .16), hue + .24);
        bare = contrast ? TEXT : Color.rgb(.79, .03 * Math.min(1, lch[1] / .16), hue + .24);
        a = readable(lch[1] < .03 ? main : Color.rgb(Math.min(lch[0], .62), Math.max(lch[1], .17), hue));
        b = readable(Color.rgb(Math.min(far[0], .80), Math.max(far[1], .095), far[1] < .015 ? hue : far[2]));
        double rich = Math.min(1, lch[1] / .16);
        double dim = hue + .24;
        faint = contrast ? TEXT : Color.rgb(.55, .045 * rich, dim);
        dusk = contrast ? ink : Color.rgb(.205, .042 * rich, dim);
        night = contrast ? ink : Color.rgb(.135, .028 * rich, dim);
        glow = Color.rgb(.50, .11 * rich, dim);
        key = contrast ? ink : Color.rgb(.315, .062 * rich, dim);
        corner = contrast ? TEXT : Color.rgb(.70, .10 * rich, dim);
        face = solid(a);
        track = contrast ? Color.rgb(.42, 0, hue) : Color.rgb(.115, .03 * rich, dim);
        line = contrast ? TEXT : Color.rgb(.385, .072 * rich, dim);
        panelled = contrast ? ink : Color.rgb(.185, .038 * rich, dim);
        picked = contrast ? Color.mix(ink, main, .3) : Color.rgb(.28, .078 * rich, dim);
        touched = contrast ? Color.mix(ink, main, .2) : Color.rgb(.235, .06 * rich, dim);
        for (Hue one : Hue.values()) icon[one.ordinal()] = contrast ? TEXT : one == Hue.MAIN ? soft : readable(readable(one.color), key, 3);
    }

    public int icon(Hue hue) { return icon[hue.ordinal()]; }
    public int full(boolean done) { return done ? icon(Icon.TICK.hue) : a; }

    Slot slot(int tint) {
        return slots.computeIfAbsent(tint, color -> {
            double[] lch = Color.lch(color);
            double chroma = Math.min(lch[1] * 1.15, .24), hue = lch[2];
            return new Slot(Color.rgb(.09, .1 * chroma, hue), Color.rgb(.17, .42 * chroma, hue), Color.rgb(.27, .55 * chroma, hue), Color.rgb(contrast ? .75 : .28, .6 * chroma, hue), contrast ? WHITE : Color.rgb(.74, .9 * chroma, hue));
        });
    }

    static int solid(int color) {
        double[] lch = Color.lch(color);
        int out = color;
        for (int i = 0; i < 60 && Color.contrast(WHITE, out) < 4.5; i++) out = Color.rgb(lch[0] -= .006, lch[1], lch[2]);
        return out;
    }

    private int readable(int color) { return readable(color, ink); }
    public static int readable(int color, int ink) { return readable(color, ink, 5); }

    private static int readable(int color, int ink, double least) {
        double[] lch = Color.lch(color);
        int out = color;
        for (int i = 0; i < 60 && Color.contrast(out, ink) < least; i++) out = Color.rgb(lch[0] += .012, lch[1], lch[2]);
        return out;
    }
}
