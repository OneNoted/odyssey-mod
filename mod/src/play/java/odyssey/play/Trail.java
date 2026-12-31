package odyssey.play;

import java.util.Arrays;
import java.util.function.IntPredicate;
import odyssey.map.Footing;
import odyssey.map.Painted;
import odyssey.map.Places;

record Trail(int[] walk, int[] room) {
    static final int STEP = 6;
    private static final int NEAR = 34, FAR = 60, APART = 1200, VIEW = 10;

    static Trail choose(int[] all) {
        Places places = new Places(all);
        int[] walk = find(all, places, 3, i -> true);
        int[] room = find(all, places, 2, i -> Math.hypot(all[i * 3] - walk[0], all[i * 3 + 2] - walk[2]) > APART);
        return new Trail(walk, room);
    }

    private static int[] find(int[] all, Places places, int stops, IntPredicate fits) {
        for (int i = 0; i < all.length / 3; i++) {
            if (!free(all, i) || !fits.test(i)) continue;
            int[] path = Arrays.copyOfRange(all, i * 3, i * 3 + 3);
            while (path != null && path.length < stops * 3) path = longer(all, path);
            if (path != null && trusted(path, places) == (stops == 3) && !trusted(Arrays.copyOf(path, 6), places)) return path;
        }
        throw new AssertionError("No walk past " + stops + " places");
    }

    private static int[] longer(int[] all, int[] path) {
        for (int i = 0; i < all.length / 3; i++) {
            boolean good = free(all, i);
            for (int at = 0; good && at < path.length; at += 3) {
                double away = Math.hypot(all[i * 3] - path[at], all[i * 3 + 2] - path[at + 2]);
                good = away >= NEAR && (at + 3 < path.length || away <= FAR && Math.abs(all[i * 3 + 1] - path[at + 1]) <= 40);
            }
            if (!good) continue;
            int[] out = Arrays.copyOf(path, path.length + 3);
            System.arraycopy(all, i * 3, out, path.length, 3);
            return out;
        }
        return null;
    }

    private static boolean free(int[] all, int i) {
        int x = all[i * 3], y = all[i * 3 + 1], z = all[i * 3 + 2];
        if (y < -50 || y > 250 || x < 1100 && z > -3900 || Math.hypot(x - 1536, z + 1800) < 700) return false;
        for (int dz = -VIEW; dz <= VIEW; dz += VIEW) for (int dx = -VIEW; dx <= VIEW; dx += VIEW) if (!Painted.inside((x >> 4) + dx, (z >> 4) + dz)) return false;
        return true;
    }

    static boolean trusted(int[] path, Places places) {
        Footing footing = new Footing();
        for (int i = 0; i < 200; i++) footing.step("NA1", places, 0, 1000, 0);
        for (int[] at : steps(path)) footing.step("NA1", places, at[0] + .5, at[1], at[2] + .5);
        return footing.proven();
    }

    static int[][] steps(int[] path) {
        java.util.List<int[]> out = new java.util.ArrayList<>();
        out.add(Arrays.copyOf(path, 3));
        for (int at = 3; at < path.length; at += 3) {
            int dx = path[at] - path[at - 3], dy = path[at + 1] - path[at - 2], dz = path[at + 2] - path[at - 1];
            int count = (int) Math.ceil(Math.max(Math.hypot(dx, dz), Math.abs(dy)) / STEP);
            for (int i = 1; i <= count; i++) out.add(new int[] {path[at - 3] + dx * i / count, path[at - 2] + dy * i / count, path[at - 1] + dz * i / count});
        }
        return out.toArray(int[][]::new);
    }
}
