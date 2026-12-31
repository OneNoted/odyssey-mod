package odyssey.map;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToIntFunction;
import odyssey.map.Sketch.Show;
import odyssey.map.World.Land;
import odyssey.map.World.Layer;
import odyssey.map.World.Spot;
import odyssey.ui.Thing;

final class Layout {
    enum Kind { NAME, PREFIX, THINGS, CLOCK }

    record Row(Kind kind, String text, List<Thing> things) {
        Row(Kind kind, String text) { this(kind, text, List.of()); }
        Row(List<Thing> things) { this(Kind.THINGS, "", things); }
        int tall() { return kind == Kind.THINGS ? THING : LINE; }
    }

    record Mark(int x, int z, List<Spot> spots, List<Thing> behind) {
        Spot spot() { return spots.getFirst(); }
        int count() { return spots.size(); }
    }

    record Label(Object owner, List<Row> rows, List<Thing> behind, int x, int z, int down) {}

    static final class Piece {
        final Label at;
        final int wide, tall, from;
        final int[] room = {FAR, FAR, FAR, FAR};
        int to;

        Piece(Label at, int wide, int tall, int band) {
            this.at = at;
            this.wide = wide;
            this.tall = tall;
            from = to = band;
        }
    }

    static final String LONGEST = "10:00";
    static final int BANDS = 14, PEEKING = 2, LINE = 10, THING = 13;
    static final double LOWEST = -6, HALF = .5, NAMES = -1, PINS = -4;
    private static final int APART = 110, TOGETHER = 40, FAR = 4000, WIDE = 26, TALL = 16, ICON = 14, BUCKETS = 4096, ASIDE = 1 << 20, FREE = -1, TAKEN = -2;
    private static final double LOOSE = 1.1;
    private static final Set<Layer> FIRST = Set.of(Layer.RAIDS, Layer.DUNGEONS);
    private static final double[] DURING = {1, Math.pow(2, HALF / 2), Math.pow(2, HALF)}, SPREAD = {0, -.17, .17, -.33, .33};
    private static final Row CLOCK = new Row(Kind.CLOCK, LONGEST), CROWN = new Row(List.of(Thing.GUILD));
    final List<List<Mark>> marks = new ArrayList<>();
    final List<Piece> pieces = new ArrayList<>();
    private final Map<Label, Piece> open = new HashMap<>();
    private final Show show;
    private final ToIntFunction<String> width;
    private final Spot nearest;
    private final int[] heads = new int[BUCKETS];
    private double[] boxes = new double[4096];
    private int[] next = new int[1024], owners = new int[1024];
    private int count, band;
    private double scale;

    static int band(double far) { return Math.clamp((int) Math.floor((far - LOWEST) / HALF), 0, BANDS - 1); }
    static double low(int band) { return band == 0 ? -31 : LOWEST + band * HALF; }
    static double high(int band) { return band == BANDS - 1 ? 31 : LOWEST + (band + 1) * HALF; }

    Layout(Show show, Areas areas, ToIntFunction<String> width) {
        this.show = show;
        this.width = width;
        World world = show.world();
        double[] me = show.me();
        nearest = show.only() == null || me == null ? null : world.nearest(show.only(), me[0], me[1]);
        List<Spot> spots = world.spots.stream().filter(spot -> show.layers().contains(spot.layer())).toList();
        boolean lands = show.layers().contains(Layer.GUILDS), owned = lands && !areas.fills.isEmpty();
        for (band = 0; band < BANDS; band++) {
            scale = Math.pow(2, LOWEST + band * HALF);
            Arrays.fill(heads, FREE);
            count = 0;
            boolean close = low(band) >= NAMES;
            if (owned && show.named() && !close) overview(areas);
            List<Mark> here = show.only() != null || !owned || low(band) >= PINS ? group(world, spots) : List.of();
            marks.add(here);
            if (me != null) fill(me[0], me[1], -8, -8, 8, 8, TAKEN);
            if (!show.named()) continue;
            for (Mark mark : here) if (FIRST.contains(mark.spot().layer())) name(mark);
            if (lands && (close || !owned)) for (Land land : world.lands) label(land);
            for (Mark mark : here) if (!FIRST.contains(mark.spot().layer()) && mark.spot().layer() != Layer.GATHERING && close) name(mark);
            for (Piece piece : pieces) if (piece.to == band && piece.at.owner instanceof Land land) roam(piece, land);
        }
    }

    private void overview(Areas areas) {
        List<Land> named = new ArrayList<>();
        for (Land land : show.world().lands) {
            Owners.Hold hold = show.owners().of(land.name());
            if (hold.guild() < 0) continue;
            List<Row> rows = new ArrayList<>(hold.hq() ? List.of(CROWN, new Row(Kind.PREFIX, show.owners().owner(land.name()).prefix())) : List.of());
            if (hold.safe(show.now()) > 0) rows.add(CLOCK);
            if (!rows.isEmpty() && center(land, land.x(), land.z(), rows, 0)) named.add(land);
            else if (hold.hq()) center(land, land.x(), land.z(), List.of(CROWN), 0);
        }
        for (Areas.Tag tag : areas.regions(Math.max(Areas.NEAR, TOGETHER / scale))) {
            List<Row> rows = List.of(new Row(Kind.PREFIX, tag.guild().prefix()));
            List<Land> placed = new ArrayList<>(tag.lands().stream().filter(land -> named.contains(land) && show.owners().of(land.name()).hq()).toList());
            if (tag.lands().size() == 1 && (tag.lands().getFirst().x1() - tag.lands().getFirst().x0()) * scale < wide(rows) * .3) continue;
            double x = tag.lands().stream().mapToInt(Land::x).average().orElse(0), z = tag.lands().stream().mapToInt(Land::z).average().orElse(0);
            List<Land> inward = tag.lands().stream().sorted(Comparator.comparingDouble(land -> Math.hypot(land.x() - x, land.z() - z))).toList();
            for (int down : new int[] {0, 12, -12}) for (Land land : inward) {
                boolean near = placed.stream().anyMatch(other -> Math.hypot(other.x() - land.x(), other.z() - land.z()) * scale < APART);
                if (!near && center(tag.guild(), land.x(), land.z(), rows, down)) placed.add(land);
            }
        }
    }

    private boolean center(Object owner, int x, int z, List<Row> rows, int down) {
        int wide = wide(rows), tall = rows.stream().mapToInt(Row::tall).sum(), top = down - tall / 2;
        if (!free(x, z, -wide / 2.0 - 2, top, wide / 2.0 + 2, top + tall)) return false;
        fill(x, z, -wide / 2.0 - 2, top, wide / 2.0 + 2, top + tall, TAKEN);
        put(new Label(owner, rows, List.of(), x, z, top), wide, tall);
        return true;
    }

    private int wide(List<Row> rows) { return rows.stream().mapToInt(row -> row.kind == Kind.THINGS ? row.things.size() * THING : width.applyAsInt(row.text)).max().orElse(0); }

    private List<Mark> group(World world, List<Spot> spots) {
        List<List<Spot>> groups = new ArrayList<>();
        List<Mark> out = new ArrayList<>();
        for (Spot spot : spots) {
            if (show.only() == null && low(band) < spot.layer().from) continue;
            double x = spot.x() * scale - ICON / 2.0 - 1, z = spot.z() * scale - TALL / 2.0;
            int met = meets(x, z, x + WIDE, z + TALL);
            if (met >= 0) groups.get(met).add(spot);
            if (met != FREE) continue;
            fill(spot.x(), spot.z(), -ICON / 2.0 - 1, -TALL / 2.0, WIDE - ICON / 2.0 - 1, TALL / 2.0, groups.size());
            groups.add(new ArrayList<>(List.of(spot)));
        }
        for (List<Spot> group : groups) {
            List<Thing> behind = new ArrayList<>(group.stream().skip(1).map(world::thing).distinct().toList());
            if (behind.size() > 1) behind.remove(world.thing(group.getFirst()));
            Spot first = group.getFirst();
            Mark mark = new Mark(first.x(), first.z(), List.copyOf(group), List.copyOf(behind.subList(0, Math.min(PEEKING, behind.size()))));
            out.add(mark);
            put(new Label(first, List.of(), mark.behind, mark.x, mark.z, 0), 0, 0);
        }
        return out;
    }

    private void name(Mark mark) {
        Spot spot = mark.spot();
        List<Row> rows = List.of(new Row(Kind.NAME, spot.name()));
        if (mark.count() > 1 || spot == nearest || spot.name().endsWith("Fast Travel")) return;
        for (int down : new int[] {14, -13}) if (center(spot, spot.x(), spot.z(), rows, down)) return;
    }

    private List<List<Row>> choices(Land land) {
        List<Row> names = land.lines().stream().map(line -> new Row(Kind.NAME, line)).toList();
        Owners.Hold hold = show.owners().of(land.name());
        if (hold.guild() < 0) return List.of(names);
        List<Row> least = new ArrayList<>(hold.hq() ? List.of(CROWN) : List.of());
        least.add(new Row(Kind.PREFIX, show.owners().owner(land.name()).prefix()));
        if (hold.safe(show.now()) > 0) least.add(CLOCK);
        List<Row> named = new ArrayList<>(least), all = named;
        named.addAll(hold.hq() ? 1 : 0, names);
        if (!hold.things().isEmpty()) {
            all = new ArrayList<>(named);
            all.add(new Row(hold.things()));
        }
        return List.of(all, named, least);
    }

    private void label(Land land) {
        double w = (land.x1() - land.x0()) * scale, h = (land.z1() - land.z0()) * scale;
        for (List<Row> rows : choices(land)) {
            int wide = wide(rows), tall = rows.stream().mapToInt(Row::tall).sum();
            if (wide > w * LOOSE || tall > h) continue;
            for (double down : SPREAD) for (double right : SPREAD) {
                if (right != 0 && Math.abs(right) * w > (w - wide) / 2 || down != 0 && Math.abs(down) * h > (h - tall) / 2) continue;
                if (center(land, land.x() + (int) (right * w / scale), land.z() + (int) (down * h / scale), rows, 0)) return;
            }
        }
    }

    private void roam(Piece piece, Land land) {
        double left = piece.at.x * scale - piece.wide / 2.0 - 2, right = left + piece.wide + 4, top = piece.at.z * scale + piece.at.down, bottom = top + piece.tall;
        double west = left - land.x0() * scale, east = land.x1() * scale - right, north = top - land.z0() * scale, south = land.z1() * scale - bottom;
        for (int i = 0; i < count * 4; i += 4) if (boxes[i + 1] < bottom && boxes[i + 3] > top) {
            if (boxes[i + 2] <= left) west = Math.min(west, left - boxes[i + 2]);
            if (boxes[i] >= right) east = Math.min(east, boxes[i] - right);
        }
        for (int i = 0; i < count * 4; i += 4) if (boxes[i] < right + Math.max(0, east) && boxes[i + 2] > left - Math.max(0, west)) {
            if (boxes[i + 3] <= top) north = Math.min(north, top - boxes[i + 3]);
            if (boxes[i + 1] >= bottom) south = Math.min(south, boxes[i + 1] - bottom);
        }
        double[] room = {west, north, east, south};
        for (int i = 0; i < 4; i++) piece.room[i] = Math.clamp((int) room[i], 0, piece.room[i]);
    }

    private void put(Label key, int wide, int tall) {
        Piece before = open.get(key);
        if (before != null && before.to == band - 1) {
            before.to = band;
            return;
        }
        Piece piece = new Piece(key, wide, tall, band);
        open.put(key, piece);
        pieces.add(piece);
    }

    private static int bucket(int x, int z) { return (x * 73856093 ^ z * 19349663) & BUCKETS - 1; }

    private boolean free(double x, double z, double x0, double z0, double x1, double z1) {
        for (int i = 0; i < DURING.length; i++) {
            double px = x * scale * DURING[i] + i * ASIDE, pz = z * scale * DURING[i];
            if (meets(px + x0, pz + z0, px + x1, pz + z1) != FREE) return false;
        }
        return true;
    }

    private void fill(double x, double z, double x0, double z0, double x1, double z1, int owner) {
        for (int i = 0; i < DURING.length; i++) {
            double px = x * scale * DURING[i] + i * ASIDE, pz = z * scale * DURING[i];
            block(px + x0, pz + z0, px + x1, pz + z1, owner);
        }
    }

    private static int cell(double at) { return (int) Math.floor(at / 32); }

    private int meets(double x0, double z0, double x1, double z1) {
        for (int z = cell(z0); z <= cell(z1); z++) for (int x = cell(x0); x <= cell(x1); x++) for (int i = heads[bucket(x, z)]; i >= 0; i = next[i]) {
            if (boxes[i * 4] < x1 && boxes[i * 4 + 2] > x0 && boxes[i * 4 + 1] < z1 && boxes[i * 4 + 3] > z0) return owners[i];
        }
        return FREE;
    }

    private void block(double x0, double z0, double x1, double z1, int owner) {
        for (int z = cell(z0); z <= cell(z1); z++) for (int x = cell(x0); x <= cell(x1); x++) {
            if (count == next.length) {
                next = Arrays.copyOf(next, count * 2);
                owners = Arrays.copyOf(owners, count * 2);
                boxes = Arrays.copyOf(boxes, count * 8);
            }
            System.arraycopy(new double[] {x0, z0, x1, z1}, 0, boxes, count * 4, 4);
            owners[count] = owner;
            next[count] = heads[bucket(x, z)];
            heads[bucket(x, z)] = count++;
        }
    }
}
