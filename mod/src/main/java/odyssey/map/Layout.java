package odyssey.map;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToIntFunction;
import odyssey.map.World.Land;
import odyssey.map.World.Layer;
import odyssey.map.World.Spot;
import odyssey.ui.Thing;

final class Layout {
    record Mark(List<Spot> spots, List<Thing> behind) {
        Spot spot() { return spots.getFirst(); }
        int count() { return spots.size(); }
    }
    record Piece(Object owner, String text, int x, int z, int down, int size, int from, List<Thing> behind) {}

    static final int BANDS = 14;
    static final double LOWEST = -6, HALF = .5, TAGS = -1.5, NAMES = -2, PINS = -4;
    private static final int WIDE = 26, TALL = 16, ICON = 14, BUCKETS = 4096;
    private static final double[] DURING = {1, Math.pow(2, HALF / 2), Math.pow(2, HALF)};
    private static final int ASIDE = 1 << 20;
    static final int PEEKING = 2;
    final List<List<Mark>> marks = new ArrayList<>();
    final List<Piece> pieces = new ArrayList<>();
    final int[] ends;
    final boolean lands;
    private final ToIntFunction<String> width;
    private final Spot nearest;
    private final int[] heads = new int[BUCKETS];
    private double[] boxes = new double[4096];
    private int[] next = new int[1024], owners = new int[1024];
    private int count;

    static int band(double far) { return Math.clamp((int) Math.floor((far - LOWEST) / HALF), 0, BANDS - 1); }
    static double low(int band) { return band == 0 ? -31 : LOWEST + band * HALF; }
    static double high(int band) { return band == BANDS - 1 ? 31 : LOWEST + (band + 1) * HALF; }

    Layout(World world, List<Areas.Label> tags, double[] me, boolean lands, boolean named, Layer only, Set<Layer> shown, ToIntFunction<String> width) {
        this.width = width;
        this.lands = lands;
        Map<Object, Integer> open = new HashMap<>();
        List<Integer> last = new ArrayList<>();
        nearest = only == null || me == null ? null : world.nearest(only, me[0], me[1]);
        List<Spot> spots = world.spots.stream().filter(spot -> shown.contains(spot.layer())).toList();
        for (int band = 0; band < BANDS; band++) {
            double scale = Math.pow(2, LOWEST + band * HALF);
            Arrays.fill(heads, -1);
            count = 0;
            if (lands && named && low(band) < TAGS) for (Areas.Label tag : tags) {
                int wide = width.applyAsInt(tag.text()), size = Math.max(tag.wide() * scale >= wide * .4 && tag.tall() * scale >= 4 ? 1 : 0, (int) Math.min(4, Math.min(tag.wide() * scale / (wide + 4), tag.tall() * scale / 9)));
                double x = tag.x() * scale, z = tag.z() * scale;
                if (size < 1 || meets(x - wide * size / 2.0 - 3, z - 5 * size, x + wide * size / 2.0 + 3, z + 5 * size) != -1) continue;
                fill(tag.x(), tag.z(), scale, -wide * size / 2.0 - 3, -5 * size, wide * size / 2.0 + 3, 5 * size, -2);
                piece(open, last, band, tag, tag.text(), -4 * size, size);
            }
            List<Spot> firsts = new ArrayList<>();
            List<List<Spot>> groups = new ArrayList<>();
            List<List<Thing>> behind = new ArrayList<>();
            if (only != null || tags.isEmpty() || !lands || low(band) >= PINS) for (Spot spot : spots) {
                if (only == null && low(band) < spot.layer().from) continue;
                double x = spot.x() * scale, z = spot.z() * scale;
                int met = meets(x - ICON / 2.0 - 1, z - TALL / 2.0, x - ICON / 2.0 - 1 + WIDE, z + TALL / 2.0);
                if (met == -2) continue;
                if (met >= 0) {
                    groups.get(met).add(spot);
                    hide(behind.get(met), world.thing(firsts.get(met)), world.thing(spot));
                    continue;
                }
                fill(spot.x(), spot.z(), scale, -ICON / 2.0 - 1, -TALL / 2.0, WIDE - ICON / 2.0 - 1, TALL / 2.0, firsts.size());
                firsts.add(spot);
                groups.add(new ArrayList<>(List.of(spot)));
                behind.add(new ArrayList<>());
            }
            List<Mark> here = new ArrayList<>();
            for (int i = 0; i < firsts.size(); i++) here.add(new Mark(List.copyOf(groups.get(i)), List.copyOf(behind.get(i))));
            marks.add(here);
            for (Mark mark : here) piece(open, last, band, mark.spot(), "", 0, 1, mark.behind());
            if (me != null) fill(me[0], me[1], scale, -8, -8, 8, 8, -3);
            if (!named) continue;
            for (Mark mark : here) if (mark.count() == 1 && (mark.spot().layer() == Layer.RAIDS || mark.spot().layer() == Layer.DUNGEONS)) name(open, last, band, scale, mark.spot());
            if (lands && (tags.isEmpty() || high(band) > NAMES)) for (Land land : world.lands) name(open, last, band, scale, land);
            for (Mark mark : here) if (mark.count() == 1 && mark.spot().layer() != Layer.GATHERING && band > 8) name(open, last, band, scale, mark.spot());
        }
        ends = last.stream().mapToInt(Integer::intValue).toArray();
    }

    private void name(Map<Object, Integer> open, List<Integer> last, int band, double scale, Object owner) {
        boolean spot = owner instanceof Spot;
        String text = owner instanceof Spot s ? s.name() : ((Land) owner).name();
        if (owner == nearest || text.endsWith("Fast Travel")) return;
        double x = owner instanceof Spot s ? s.x() : ((Land) owner).x(), z = owner instanceof Spot s ? s.z() : ((Land) owner).z(), half = width.applyAsInt(text) / 2.0 + 3;
        if (owner instanceof Land land && half * 2 - 6 > (land.x1() - land.x0()) * scale * 1.6) return;
        for (int down : spot ? new int[] {9, -18} : new int[] {-3, 7, -15, 11, -19}) {
            if (!free(x, z, scale, -half, down - 2, half, down + 10)) continue;
            fill(x, z, scale, -half, down - 2, half, down + 10, 0);
            piece(open, last, band, owner, text, down, 1);
            return;
        }
    }

    private static void hide(List<Thing> behind, Thing first, Thing next) {
        if (behind.size() == PEEKING && behind.getLast() != first) return;
        if (next == first && !behind.isEmpty() || behind.contains(next)) return;
        if (behind.size() == PEEKING) behind.removeLast();
        behind.add(next);
    }

    private void piece(Map<Object, Integer> open, List<Integer> last, int band, Object owner, String text, int down, int size) { piece(open, last, band, owner, text, down, size, List.of()); }

    private void piece(Map<Object, Integer> open, List<Integer> last, int band, Object owner, String text, int down, int size, List<Thing> behind) {
        Object key = List.of(owner, text, down, size, behind);
        Integer before = open.get(key);
        if (before != null && last.get(before) == band - 1) {
            last.set(before, band);
            return;
        }
        open.put(key, pieces.size());
        pieces.add(switch (owner) {
            case Spot spot -> new Piece(owner, text, spot.x(), spot.z(), down, size, band, behind);
            case Areas.Label tag -> new Piece(owner, text, tag.x(), tag.z(), down, size, band, behind);
            default -> new Piece(owner, text, ((Land) owner).x(), ((Land) owner).z(), down, size, band, behind);
        });
        last.add(band);
    }

    private static int bucket(int x, int z) { return (x * 73856093 ^ z * 19349663) & BUCKETS - 1; }

    private boolean free(double x, double z, double scale, double x0, double z0, double x1, double z1) {
        for (int i = 0; i < DURING.length; i++) {
            double px = x * scale * DURING[i] + i * ASIDE, pz = z * scale * DURING[i];
            if (meets(px + x0, pz + z0, px + x1, pz + z1) != -1) return false;
        }
        return true;
    }

    private void fill(double x, double z, double scale, double x0, double z0, double x1, double z1, int owner) {
        for (int i = 0; i < DURING.length; i++) {
            double px = x * scale * DURING[i] + i * ASIDE, pz = z * scale * DURING[i];
            block(px + x0, pz + z0, px + x1, pz + z1, owner);
        }
    }

    private int meets(double x0, double z0, double x1, double z1) {
        for (int z = (int) Math.floor(z0 / 32); z <= (int) Math.floor(z1 / 32); z++) for (int x = (int) Math.floor(x0 / 32); x <= (int) Math.floor(x1 / 32); x++)
            for (int i = heads[bucket(x, z)]; i >= 0; i = next[i]) if (boxes[i * 4] < x1 && boxes[i * 4 + 2] > x0 && boxes[i * 4 + 1] < z1 && boxes[i * 4 + 3] > z0) return owners[i];
        return -1;
    }

    private void block(double x0, double z0, double x1, double z1, int owner) {
        for (int z = (int) Math.floor(z0 / 32); z <= (int) Math.floor(z1 / 32); z++) for (int x = (int) Math.floor(x0 / 32); x <= (int) Math.floor(x1 / 32); x++) {
            if (count == next.length) {
                next = Arrays.copyOf(next, count * 2);
                owners = Arrays.copyOf(owners, count * 2);
                boxes = Arrays.copyOf(boxes, count * 8);
            }
            boxes[count * 4] = x0;
            boxes[count * 4 + 1] = z0;
            boxes[count * 4 + 2] = x1;
            boxes[count * 4 + 3] = z1;
            owners[count] = owner;
            next[count] = heads[bucket(x, z)];
            heads[bucket(x, z)] = count++;
        }
    }
}
