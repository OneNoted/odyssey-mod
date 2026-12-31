package odyssey.map;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import odyssey.map.World.Land;

final class Areas {
    record Box(int guild, int x, int z, int wide, int tall) {}
    record Line(int guild, int x, int z, int wide, int tall, int right, int down) {}
    record Label(String text, int guild, int x, int z, int wide, int tall) {}

    static final int CELL = 4, REACH = 24;
    final List<Box> fills = new ArrayList<>();
    final List<Line> edges = new ArrayList<>(), seams = new ArrayList<>();
    final List<Label> labels = new ArrayList<>();
    private final int left, top, columns, rows;
    private final short[] land;
    private final short[] guild;

    final World world;
    final Owners owners;

    Areas(World world, Owners owners) {
        this.world = world;
        this.owners = owners;
        left = Math.floorDiv(world.minX - REACH, CELL) - 1;
        top = Math.floorDiv(world.minZ - REACH, CELL) - 1;
        columns = Math.floorDiv(world.maxX + REACH, CELL) + 2 - left;
        rows = Math.floorDiv(world.maxZ + REACH, CELL) + 2 - top;
        land = new short[columns * rows];
        guild = new short[columns * rows];
        byte[] away = new byte[columns * rows];
        Arrays.fill(land, (short) -1);
        Arrays.fill(guild, (short) -1);
        Arrays.fill(away, Byte.MAX_VALUE);
        for (int i = 0; i < world.lands.size(); i++) {
            Land one = world.lands.get(i);
            for (int z = Math.floorDiv(one.z0() - REACH, CELL); z <= Math.floorDiv(one.z1() + REACH, CELL); z++) for (int x = Math.floorDiv(one.x0() - REACH, CELL); x <= Math.floorDiv(one.x1() + REACH, CELL); x++) {
                int cx = x * CELL + CELL / 2, cz = z * CELL + CELL / 2, far = Math.max(0, Math.max(Math.max(one.x0() - cx, cx - one.x1()), Math.max(one.z0() - cz, cz - one.z1()))), at = (z - top) * columns + x - left;
                if (far > REACH || far >= away[at]) continue;
                away[at] = (byte) far;
                land[at] = (short) i;
            }
        }
        int[] holds = world.lands.stream().mapToInt(one -> owners.guild(one.name())).toArray();
        for (int at = 0; at < land.length; at++) if (land[at] >= 0) guild[at] = (short) holds[land[at]];
        fill();
        for (boolean across : new boolean[] {true, false}) lines(across);
        if (!owners.guilds().isEmpty()) name(owners);
    }

    private void fill() {
        boolean[] done = new boolean[guild.length];
        for (int z = 0; z < rows; z++) for (int x = 0; x < columns; x++) {
            int at = z * columns + x, mine = guild[at];
            if (mine < 0 || done[at]) continue;
            int wide = 1, tall = 1;
            while (x + wide < columns && guild[at + wide] == mine && !done[at + wide]) wide++;
            grow: for (; z + tall < rows; tall++) for (int i = 0; i < wide; i++) if (guild[at + tall * columns + i] != mine || done[at + tall * columns + i]) break grow;
            for (int j = 0; j < tall; j++) Arrays.fill(done, at + j * columns, at + j * columns + wide, true);
            fills.add(new Box(mine, (left + x) * CELL, (top + z) * CELL, wide * CELL, tall * CELL));
        }
    }

    private void lines(boolean across) {
        int runs = across ? rows : columns, steps = across ? columns : rows, next = across ? columns : 1, step = across ? 1 : columns;
        for (int run = 0; run + 1 < runs; run++) for (int side = 0; side < 3; side++) for (int i = 0, from = 0, open = Integer.MIN_VALUE; i <= steps; i++) {
            int kind = Integer.MIN_VALUE;
            if (i < steps) {
                int a = run * next + i * step, b = a + next, mine = side == 1 ? b : a, other = side == 1 ? a : b;
                if (side < 2 && guild[mine] >= 0 && guild[mine] != guild[other]) kind = guild[mine];
                if (side == 2 && land[a] != land[b] && guild[a] == guild[b] && (guild[a] >= 0 || land[a] >= 0 || land[b] >= 0)) kind = guild[a];
            }
            if (kind == open) continue;
            if (open != Integer.MIN_VALUE) {
                int x = (left + (across ? from : run + 1)) * CELL, z = (top + (across ? run + 1 : from)) * CELL, length = (i - from) * CELL, in = side == 0 ? -1 : 0;
                (side == 2 ? seams : edges).add(new Line(open, x, z, across ? length : 0, across ? 0 : length, across ? 0 : in, across ? in : 0));
            }
            open = kind;
            from = i;
        }
    }

    private void name(Owners owners) {
        int[] deep = new int[guild.length], group = new int[guild.length];
        for (int z = 0; z < rows; z++) for (int x = 0; x < columns; x++) {
            int at = z * columns + x;
            if (guild[at] < 0) continue;
            deep[at] = x == 0 || z == 0 ? 1 : 1 + Math.min(same(at, at - 1, deep), Math.min(same(at, at - columns, deep), same(at, at - columns - 1, deep)));
        }
        ArrayDeque<Integer> open = new ArrayDeque<>();
        for (int start = 0; start < guild.length; start++) {
            if (guild[start] < 0 || group[start] != 0) continue;
            int best = start, count = 0;
            group[start] = 1;
            open.add(start);
            while (!open.isEmpty()) {
                int at = open.poll();
                count++;
                if (deep[at] > deep[best]) best = at;
                for (int to : new int[] {at - 1, at + 1, at - columns, at + columns}) if (to >= 0 && to < guild.length && group[to] == 0 && guild[to] == guild[start]) {
                    group[to] = 1;
                    open.add(to);
                }
            }
            if (count < 200) continue;
            int side = deep[best], x = best % columns - side + 1, z = best / columns - side + 1, wide = side;
            int from = x, to = x + side;
            while (from > 0 && column(from - 1, z, side, guild[start])) from--;
            while (to < columns && column(to, z, side, guild[start])) to++;
            wide = to - from;
            labels.add(new Label(owners.guilds().get(guild[start]).prefix(), guild[start], (left + from) * CELL + wide * CELL / 2, (top + z) * CELL + side * CELL / 2, wide * CELL, side * CELL));
        }
        labels.sort((a, b) -> Integer.compare(Math.min(b.wide, b.tall * 3), Math.min(a.wide, a.tall * 3)));
    }

    private boolean column(int x, int z, int side, int mine) {
        for (int i = 0; i < side; i++) if (guild[(z + i) * columns + x] != mine) return false;
        return true;
    }

    private int same(int at, int other, int[] deep) { return guild[at] == guild[other] ? deep[other] : 0; }
}
