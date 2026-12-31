package odyssey.hud;

import java.util.ArrayList;
import java.util.List;

final class Room {
    private Room() {}

    static Box[] settle(Box[] wanted, int first, List<Box> taken, Frame f) {
        Box[] out = new Box[wanted.length];
        List<Box> solid = new ArrayList<>(wanted.length);
        if (first >= 0) solid.add(out[first] = wanted[first]);
        for (int i = 0; i < wanted.length; i++) if (i != first && (first < 0 || !wanted[i].hits(wanted[first])) && !wanted[i].hits(solid)) solid.add(out[i] = wanted[i]);
        for (int i = 0; i < wanted.length; i++) if (out[i] == null) solid.add(out[i] = nearest(wanted[i], solid, taken, f));
        return out;
    }

    static Box nearest(Box want, List<Box> solid, List<Box> taken, Frame f) {
        List<Box> avoid = new ArrayList<>(solid);
        for (Box one : taken) if (!want.hits(one)) avoid.add(one);
        if (!want.hits(avoid)) return want;
        Box clear = closest(want, avoid, f), least = clear == null ? closest(want, solid, f) : clear;
        return least == null ? want : least;
    }

    static Box free(Box want, List<Box> avoid, Frame f) {
        Box clear = want.hits(avoid) ? closest(want, avoid, f) : want;
        return clear == null ? want : clear;
    }

    private static Box closest(Box want, List<Box> avoid, Frame f) {
        int n = avoid.size(), g = f.gap(), m = f.margin();
        int[] xs = new int[n * 2 + 3], ys = new int[n * 2 + 3];
        for (int i = 0; i < n; i++) {
            Box one = avoid.get(i);
            xs[i * 2] = f.down(one.x() - g - want.w());
            xs[i * 2 + 1] = f.up(one.right() + g);
            ys[i * 2] = f.down(one.y() - g - want.h());
            ys[i * 2 + 1] = f.up(one.bottom() + g);
        }
        xs[n * 2] = want.x();
        xs[n * 2 + 1] = m;
        xs[n * 2 + 2] = f.down(f.w() - m - want.w());
        ys[n * 2] = want.y();
        ys[n * 2 + 1] = m;
        ys[n * 2 + 2] = f.down(f.h() - m - want.h());
        long least = Long.MAX_VALUE;
        Box best = null;
        for (int x : xs) {
            long dx = x - want.x();
            if (x < 0 || x + want.w() > f.w() || dx * dx >= least) continue;
            for (int y : ys) {
                long dy = y - want.y(), cost = dx * dx + dy * dy;
                if (y < 0 || y + want.h() > f.h() || cost >= least) continue;
                Box spot = want.to(x, y);
                if (spot.hits(avoid)) continue;
                least = cost;
                best = spot;
            }
        }
        return best;
    }
}
