package odyssey.hud;

import java.util.ArrayList;
import java.util.List;

final class Magnets {
    record Guide(boolean upright, int at, int from, int to) {}
    record Pull(Box landing, List<Guide> guides) {}
    private record Spot(int pos, int line, Box to) {}

    private final Frame f;
    private final List<Box> all, zones;
    private List<Box> others, taken;
    private final int reach;

    Magnets(Frame f, List<Box> others, List<Box> taken, int dots) {
        this.f = f;
        all = others;
        zones = taken;
        reach = dots * f.dot();
    }

    Pull pull(Box raw) {
        Box core = new Box(raw.x() + reach, raw.y() + reach, raw.w() - 2 * reach, raw.h() - 2 * reach);
        taken = zones.stream().filter(one -> !one.hits(core)).toList();
        others = all.stream().filter(one -> !one.hits(core)).toList();
        Spot x = best(raw, true), y = best(x == null ? raw : raw.to(x.pos, raw.y()), false);
        Box landing = raw.to(f.near(x == null ? raw.x() : x.pos), f.near(y == null ? raw.y() : y.pos)).within(f);
        List<Guide> guides = new ArrayList<>(2);
        if (x != null) guides.add(guide(x, landing, true));
        if (y != null) guides.add(guide(y, landing, false));
        return new Pull(landing, guides);
    }

    private static Guide guide(Spot spot, Box landing, boolean upright) {
        if (spot.to == null) return new Guide(upright, spot.line, Integer.MIN_VALUE, Integer.MAX_VALUE);
        int from = upright ? Math.min(landing.y(), spot.to.y()) : Math.min(landing.x(), spot.to.x());
        return new Guide(upright, spot.line, from, upright ? Math.max(landing.bottom(), spot.to.bottom()) : Math.max(landing.right(), spot.to.right()));
    }

    private Spot best(Box raw, boolean across) {
        List<Spot> all = new ArrayList<>();
        int at = across ? raw.x() : raw.y(), size = across ? raw.w() : raw.h(), room = across ? f.w() : f.h(), m = f.margin(), g = f.gap();
        all.add(new Spot(m, m, null));
        all.add(new Spot(room - m - size, room - m, null));
        all.add(new Spot(f.down((room - size) / 2), f.down(room / 2), null));
        for (Box o : others) {
            int from = across ? o.x() : o.y(), to = across ? o.right() : o.bottom();
            beside(all, raw, o, across, size, g);
            all.add(new Spot(from, from, o));
            all.add(new Spot(to - size, to, o));
            all.add(new Spot((from + to - size) / 2, (from + to) / 2, o));
        }
        for (Box o : taken) beside(all, raw, o, across, size, g);
        for (Box a : others) for (Box b : others) if (a != b && level(raw, a, across) && level(raw, b, across)) even(all, a, b, across, size);
        Spot best = null;
        for (Spot spot : all) {
            int away = Math.abs(spot.pos - at);
            if (away >= reach || spot.pos < 0 || spot.pos + size > room || best != null && away >= Math.abs(best.pos - at)) continue;
            if (!(across ? raw.to(spot.pos, raw.y()) : raw.to(raw.x(), spot.pos)).hits(taken)) best = spot;
        }
        return best;
    }

    private void beside(List<Spot> all, Box raw, Box o, boolean across, int size, int g) {
        if (!level(raw, o, across)) return;
        int from = across ? o.x() : o.y(), to = across ? o.right() : o.bottom();
        all.add(new Spot(to + g, to + g, o));
        all.add(new Spot(from - g - size, from - g, o));
    }

    private static void even(List<Spot> all, Box a, Box b, boolean across, int size) {
        int end = across ? a.right() : a.bottom(), next = across ? b.x() : b.y(), from = across ? a.x() : a.y(), to = across ? b.right() : b.bottom(), gap = next - end;
        if (gap <= 0) return;
        all.add(new Spot(to + gap, to + gap, b));
        all.add(new Spot(from - gap - size, from - gap, a));
        if (gap <= size) return;
        int pos = (end + next - size) / 2;
        all.add(new Spot(pos, pos, a));
    }

    private boolean level(Box a, Box b, boolean across) {
        return across ? a.y() < b.bottom() + reach && b.y() < a.bottom() + reach : a.x() < b.right() + reach && b.x() < a.right() + reach;
    }
}
