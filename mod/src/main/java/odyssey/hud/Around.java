package odyssey.hud;

import java.util.Map;

public final class Around {
    public double x, y, z, seconds;
    public float yaw;
    public boolean calm = true;
    public Map<String, Integer> carried = Map.of();

    double away(double toX, double toZ) { return Math.hypot(toX - x, toZ - z); }
    float turn(double toX, double toZ) { return wrap((float) Math.toDegrees(Math.atan2(toX - x, z - toZ)) - heading()); }
    float heading() { return wrap(yaw + 180); }

    static float wrap(float degrees) {
        float out = degrees % 360;
        return out > 180 ? out - 360 : out <= -180 ? out + 360 : out;
    }

    static String far(double blocks) { return blocks < 1000 ? Math.round(blocks) + " m" : String.format(java.util.Locale.ROOT, "%.1f km", blocks / 1000); }
}
