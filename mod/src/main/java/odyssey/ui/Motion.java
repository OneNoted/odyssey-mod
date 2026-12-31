package odyssey.ui;

public final class Motion {
    public static final int NONE = 0, GLIDE = 1, OUT = 2, IN = 3, LOOP = 4;
    private static final float RATE = 37;
    private static final float[] LENGTH = {0, .24f, .33f, .08f, 1.1f};

    private Motion() {}

    public static float length(int curve) { return LENGTH[curve]; }

    public static float offset(int curve, float t, float d, float x, float v) {
        if (curve == LOOP) return x * (1 - t / d % 1);
        if (curve == NONE || t >= d) return 0;
        if (curve == OUT) return x * cube(1 - t / d);
        if (curve == IN) return x * (1 - cube(t / d));
        return (float) Math.exp(-RATE * t) * (x + (v + RATE * x) * t);
    }

    public static float speed(int curve, float t, float d, float x, float v) {
        if (curve == LOOP) return -x / d;
        if (curve == NONE || t >= d) return 0;
        if (curve == OUT) return -3 * x / d * (1 - t / d) * (1 - t / d);
        if (curve == IN) return -3 * x / d * (t / d) * (t / d);
        return (float) Math.exp(-RATE * t) * (v - RATE * (v + RATE * x) * t);
    }

    public static float done(int curve, float t, float d) { return curve == LOOP ? 1 : Math.clamp(1 - offset(curve, t, d, 1, 0), 0, 1); }

    private static float cube(float k) { return k * k * k; }
}
