package odyssey.map;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.IntStream;
import odyssey.map.World.Land;

final class Areas {
    record Box(Land land, int x, int z, int wide, int tall) {}
    record Line(int guild, int x, int z, int wide, int tall, int right, int down) {}
    record Tag(Owners.Guild guild, List<Land> lands) {}

    static final int GAP = 24, NEAR = 64;
    private static final int NOTHING = -1, OPEN = Integer.MIN_VALUE;
    final World world;
    final Owners owners;
    final List<Box> fills = new ArrayList<>();
    final List<Line> edges = new ArrayList<>(), seams = new ArrayList<>();
    private final int[] xs, zs, guilds;
    private final int columns, rows;
    private final short[] cells;

    Areas(World world, Owners owners) {
        this.world = world;
        this.owners = owners;
        xs = world.lands.stream().flatMapToInt(land -> IntStream.of(land.x0() - 1, land.x0(), land.x1(), land.x1() + 1)).sorted().distinct().toArray();
        zs = world.lands.stream().flatMapToInt(land -> IntStream.of(land.z0() - 1, land.z0(), land.z1(), land.z1() + 1)).sorted().distinct().toArray();
        guilds = world.lands.stream().mapToInt(land -> owners.guild(land.name())).toArray();
        columns = Math.max(0, xs.length - 1);
        rows = Math.max(0, zs.length - 1);
        cells = new short[columns * rows];
        Arrays.fill(cells, (short) NOTHING);
        for (int i = 0; i < guilds.length; i++) {
            Land land = world.lands.get(i);
            int left = Arrays.binarySearch(xs, land.x0()), right = Arrays.binarySearch(xs, land.x1()), bottom = Arrays.binarySearch(zs, land.z1());
            for (int z = Arrays.binarySearch(zs, land.z0()); z < bottom; z++) Arrays.fill(cells, z * columns + left, z * columns + right, (short) i);
        }
        for (int z = 0; z < rows; z++) close(xs, z * columns, 1);
        for (int x = 0; x < columns; x++) close(zs, x, columns);
        fill();
        for (int z = 1; z < rows; z++) lines(xs, z * columns, 1, zs[z], columns, true);
        for (int x = 1; x < columns; x++) lines(zs, x, columns, xs[x], 1, false);
    }

    private int guild(int cell) { return cells[cell] < 0 ? NOTHING : guilds[cells[cell]]; }

    private void close(int[] at, int start, int step) {
        for (int i = 0, last = -1; i < at.length - 1; i++) {
            int cell = start + i * step;
            if (cells[cell] < 0) continue;
            boolean gap = last >= 0 && last < i - 1 && at[i] - at[last + 1] <= GAP && guild(cell) >= 0 && guild(cell) == guild(start + last * step);
            for (int j = last + 1; gap && j < i; j++) cells[start + j * step] = cells[cell];
            last = i;
        }
    }

    private void fill() {
        boolean[] done = new boolean[cells.length];
        for (int z = 0; z < rows; z++) for (int x = 0; x < columns; x++) {
            int at = z * columns + x, mine = cells[at], right = x + 1, bottom = z + 1;
            if (mine < 0 || guilds[mine] < 0 || done[at]) continue;
            while (right < columns && cells[z * columns + right] == mine && !done[z * columns + right]) right++;
            while (bottom < rows && same(bottom * columns + x, bottom * columns + right, mine, done)) bottom++;
            for (int row = z; row < bottom; row++) Arrays.fill(done, row * columns + x, row * columns + right, true);
            fills.add(new Box(world.lands.get(mine), xs[x], zs[z], xs[right] - xs[x], zs[bottom] - zs[z]));
        }
    }

    private boolean same(int from, int to, int mine, boolean[] done) { return IntStream.range(from, to).allMatch(at -> cells[at] == mine && !done[at]); }

    private void lines(int[] along, int start, int step, int across, int back, boolean flat) {
        for (int side = 0; side < 3; side++) for (int i = 0, from = 0, open = OPEN; i < along.length; i++) {
            int kind = i < along.length - 1 ? kind(start + i * step - back, start + i * step, side) : OPEN;
            if (kind == open) continue;
            if (open != OPEN) {
                int in = side == 0 ? -1 : 0, length = along[i] - along[from];
                Line line = flat ? new Line(open, along[from], across, length, 0, 0, in) : new Line(open, across, along[from], 0, length, in, 0);
                (side == 2 ? seams : edges).add(line);
            }
            open = kind;
            from = i;
        }
    }

    private int kind(int before, int after, int side) {
        int mine = guild(side == 1 ? after : before), other = guild(side == 1 ? before : after);
        if (side < 2) return mine >= 0 && mine != other ? mine : OPEN;
        if (cells[before] == cells[after] || mine != other) return OPEN;
        return mine;
    }

    private static int root(int[] joined, int land) {
        while (joined[land] != land) land = joined[land];
        return land;
    }

    List<Tag> regions(double near) {
        int[] joined = IntStream.range(0, guilds.length).toArray();
        for (int i = 0; i < guilds.length; i++) for (int j = 0; j < i; j++) {
            if (guilds[i] >= 0 && guilds[i] == guilds[j] && world.lands.get(i).away(world.lands.get(j)) <= near) joined[root(joined, i)] = root(joined, j);
        }
        Map<Integer, List<Land>> groups = new TreeMap<>();
        for (int i = 0; i < guilds.length; i++) if (guilds[i] >= 0) groups.computeIfAbsent(root(joined, i), key -> new ArrayList<>()).add(world.lands.get(i));
        return groups.values().stream().map(lands -> new Tag(owners.owner(lands.getFirst().name()), lands)).sorted(Comparator.comparingInt(tag -> -tag.lands.size())).toList();
    }
}
