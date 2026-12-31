package odyssey.map;

import java.util.regex.Pattern;

public final class Footing {
    static final int SETTLE = 100, JUMP = 24, REACH = 16, HEIGHT = 8, APART = 32, WANTED = 3;
    private static final Pattern NUMBERED = Pattern.compile("Global \\[([A-Z]{2,3}[0-9]{1,3})]");
    private final int[] passed = new int[WANTED * 2];
    private String world = "";
    private double x, y, z;
    private int walk, ticks, met;

    public static String numbered(String entry) {
        var found = NUMBERED.matcher(entry == null ? "" : entry.strip());
        return found.matches() ? found.group(1) : "";
    }

    public int walk() { return walk; }
    public boolean settled() { return !world.isEmpty() && ticks > SETTLE; }
    public boolean proven() { return settled() && met == WANTED; }

    public void lost() {
        walk++;
        ticks = met = 0;
        world = "";
    }

    public void step(String now, Places places, double toX, double toY, double toZ) {
        if (!now.equals(world)) {
            if (!world.isEmpty()) lost();
            world = now;
            ticks = met = 0;
        } else if (ticks > 0 && Math.max(Math.hypot(toX - x, toZ - z), Math.abs(toY - y)) > JUMP) {
            walk++;
            met = 0;
        }
        x = toX;
        y = toY;
        z = toZ;
        ticks++;
        if (world.isEmpty() || places == null || met == WANTED) return;
        long place = places.near(x, y, z, REACH, HEIGHT);
        if (place == Long.MIN_VALUE) return;
        int placeX = (int) (place >> 32), placeZ = (int) place;
        for (int i = 0; i < met; i++) if (Math.hypot(passed[i * 2] - placeX, passed[i * 2 + 1] - placeZ) < APART) return;
        passed[met * 2] = placeX;
        passed[met++ * 2 + 1] = placeZ;
    }
}
