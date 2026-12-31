package odyssey.map;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.concurrent.atomic.AtomicIntegerArray;
import odyssey.settings.Shared;

public final class Painted implements Source {
    public static final Grid GRID = new Grid(-2560, -6144, 18, 24, 5);
    private static final int MAGIC = 0x4C414E44, FORMAT = 1, FORGETTING = 8, MASK = 64, COUNTS = 14336, WIDE = GRID.columns() * 16, TALL = GRID.rows() * 16, HEAD = 16384, WATER = 12, PIXELS = SIDE * SIDE;
    private static final int EDGE = 3, CLOSE = 64, LIFT = 4096, ALIKE = 243, VARIED = 8, LOW = 0, NORMAL = 1, HIGH = 2;
    // https://raw.githubusercontent.com/Wynntils/Static-Storage/main/Reference/maps.json
    private static final int[] ROOM = {1536 >> 4, -2048 >> 4, 2559 >> 4, -1537 >> 4};
    private final Shared shared;
    private MappedByteBuffer file;
    private final int[] palette;
    private final int[] base = new int[GRID.levels()];
    private final int heights, lows;
    private final int[] known = new int[GRID.columns() * GRID.rows()];
    private final boolean[] seen = new boolean[WIDE * TALL];
    private final byte[] solid = new byte[(WIDE + 1) * (TALL + 1)];
    private final AtomicIntegerArray versions = new AtomicIntegerArray(GRID.tiles());

    public Painted(Path path, int[] palette) throws IOException {
        this.palette = palette;
        int at = HEAD;
        base[0] = at;
        heights = at += GRID.columns() * GRID.rows() * PIXELS;
        at += GRID.columns() * GRID.rows() * PIXELS;
        for (int level = 1; level < base.length; level++) {
            base[level] = at;
            at += GRID.columns(level) * GRID.rows(level) * BYTES;
        }
        lows = at;
        int size = at + WIDE * TALL * 2;
        shared = new Shared(path.resolveSibling("painted.lock"));
        shared.alone(() -> open(path, size));
    }

    private void open(Path path, int at) throws IOException {
        if (Files.exists(path) && sound(path, lows)) try (FileChannel older = FileChannel.open(path, StandardOpenOption.WRITE)) {
            older.write(ByteBuffer.allocate(1), at - 1);
        }
        if (Files.exists(path) && !sound(path, at)) Files.move(path, path.resolveSibling("painted.unknown"), StandardCopyOption.REPLACE_EXISTING);
        if (!Files.exists(path)) try (FileChannel fresh = FileChannel.open(path, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE, StandardOpenOption.SPARSE)) {
            fresh.write(ByteBuffer.allocate(1), at - 1);
            fresh.write(ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putInt(MAGIC).putInt(FORMAT).flip(), 0);
        }
        try (FileChannel channel = FileChannel.open(path, StandardOpenOption.READ, StandardOpenOption.WRITE)) {
            file = channel.map(FileChannel.MapMode.READ_WRITE, 0, at);
        }
        file.order(ByteOrder.LITTLE_ENDIAN);
        if (file.getInt(FORGETTING) != 0) wipe();
        for (int bit = 0; bit < seen.length; bit++) {
            seen[bit] = marked(bit);
            int tile = (bit / WIDE >> 4) * GRID.columns() + (bit % WIDE >> 4);
            if (seen[bit] && file.getInt(COUNTS + tile * 4) == 0) count(tile);
        }
        for (int tile = 0; tile < known.length; tile++) known[tile] = file.getInt(COUNTS + tile * 4);
        for (int z = 0; z <= TALL; z++) for (int x = 0; x <= WIDE; x++) solid[z * (WIDE + 1) + x] = reach(x, z);
        for (int z = 0; z < TALL; z++) for (int x = 0; x < WIDE; x++) if (painted(x, z)) for (int level = 0; level < GRID.levels(); level++) versions.set(GRID.tile(level, x >> 4 + level, z >> 4 + level), 1);
    }

    private static boolean sound(Path path, int size) throws IOException {
        if (Files.size(path) != size) return false;
        ByteBuffer head = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN);
        try (FileChannel channel = FileChannel.open(path, StandardOpenOption.READ)) {
            channel.read(head, 0);
        }
        return head.getInt(0) == MAGIC && head.getInt(4) == FORMAT;
    }

    public static boolean inside(int chunkX, int chunkZ) {
        if (chunkX >= ROOM[0] && chunkZ >= ROOM[1] && chunkX <= ROOM[2] && chunkZ <= ROOM[3]) return false;
        int x = chunkX - (GRID.left() >> 4), z = chunkZ - (GRID.top() >> 4);
        return x >= 0 && z >= 0 && x < WIDE && z < TALL;
    }

    private boolean marked(int bit) { return (file.get(MASK + (bit >> 3)) >> (bit & 7) & 1) != 0; }

    private void count(int tile) { file.putInt(COUNTS + tile * 4, known[tile] = Math.max(1, file.getInt(COUNTS + tile * 4) + 1)); }

    private void alone(Runnable change) {
        try {
            shared.alone(() -> {
                follow();
                change.run();
            });
        } catch (IOException failed) {
            throw new UncheckedIOException(failed);
        }
    }

    public void refresh() { alone(() -> {}); }

    private void follow() {
        if (file.getInt(FORGETTING) != 0) wipe();
        for (int tile = 0; tile < known.length; tile++) {
            int now = file.getInt(COUNTS + tile * 4);
            if (now == known[tile]) continue;
            known[tile] = now;
            int left = tile % GRID.columns() * 16, top = tile / GRID.columns() * 16;
            for (int z = top; z < top + 16; z++) for (int x = left; x < left + 16; x++) seen[z * WIDE + x] = marked(z * WIDE + x);
            changed(left, top, left + 15, top + 15);
        }
    }

    private boolean painted(int x, int z) {
        return x >= 0 && z >= 0 && x < WIDE && z < TALL && seen[z * WIDE + x];
    }

    public boolean covers(int chunkX, int chunkZ) { return painted(chunkX - (GRID.left() >> 4), chunkZ - (GRID.top() >> 4)); }

    private byte reach(int x, int z) {
        double nearest = EDGE;
        for (int dz = -EDGE; dz < EDGE; dz++) for (int dx = -EDGE; dx < EDGE; dx++) {
            if (!painted(x + dx, z + dz)) nearest = Math.min(nearest, Math.hypot(dx < 0 ? -dx - 1 : dx, dz < 0 ? -dz - 1 : dz));
        }
        double k = nearest / EDGE;
        return (byte) Math.round(255 * k * k * (3 - 2 * k));
    }

    private void changed(int x0, int z0, int x1, int z1) {
        for (int row = Math.max(0, z0 - EDGE); row <= Math.min(TALL, z1 + EDGE + 1); row++) for (int column = Math.max(0, x0 - EDGE); column <= Math.min(WIDE, x1 + EDGE + 1); column++)
            solid[row * (WIDE + 1) + column] = reach(column, row);
        for (int level = 0; level < GRID.levels(); level++) for (int row = Math.max(0, z0 - EDGE) >> 4 + level; row <= Math.min(TALL - 1, z1 + EDGE) >> 4 + level; row++)
            for (int column = Math.max(0, x0 - EDGE) >> 4 + level; column <= Math.min(WIDE - 1, x1 + EDGE) >> 4 + level; column++) versions.incrementAndGet(GRID.tile(level, column, row));
    }

    @Override
    public Grid grid() { return GRID; }
    @Override
    public boolean has(int tile) { return versions.get(tile) != 0; }
    @Override
    public int version(int tile) { return versions.get(tile); }

    private static int spot(int level, int x, int z) { return ((z >> 8) * GRID.columns(level) + (x >> 8)) * PIXELS + ((z & 255) << 8 | x & 255); }

    public void paint(Held.Seen seen) { paint(seen.x(), seen.z(), seen.colors(), seen.tops(), seen.depths()); }

    private static short low(short[] tops) {
        int low = Short.MAX_VALUE;
        for (short top : tops) low = Math.min(low, top);
        return (short) (low + LIFT);
    }

    public boolean matches(Held.Seen seen) {
        int cx = seen.x() - (GRID.left() >> 4), cz = seen.z() - (GRID.top() >> 4), same = 0;
        if (!painted(cx, cz) || Math.abs(file.getShort(lows + (cz * WIDE + cx) * 2) - low(seen.tops())) > CLOSE) return false;
        java.util.BitSet kinds = new java.util.BitSet();
        for (int i = 0; i < 256; i++) {
            int at = spot(0, (cx << 4) + (i & 15), (cz << 4) + (i >> 4)), color = seen.colors()[i] & 63;
            if ((file.get(base[0] + at) >> 2 & 63) == color && file.get(heights + at) == (byte) seen.tops()[i]) same++;
            kinds.set(color << 8 | seen.tops()[i] & 255);
        }
        return same >= ALIKE && kinds.cardinality() >= VARIED;
    }

    public void paint(int chunkX, int chunkZ, byte[] colors, short[] tops, byte[] depths) {
        if (inside(chunkX, chunkZ)) alone(() -> put(chunkX, chunkZ, colors, tops, depths));
    }

    private void put(int chunkX, int chunkZ, byte[] colors, short[] tops, byte[] depths) {
        int cx = chunkX - (GRID.left() >> 4), cz = chunkZ - (GRID.top() >> 4), left = cx << 4, top = cz << 4;
        file.putShort(lows + (cz * WIDE + cx) * 2, low(tops));
        for (int i = 0; i < 256; i++) file.put(heights + spot(0, left + (i & 15), top + (i >> 4)), (byte) tops[i]);
        for (int i = 0; i < 256; i++) {
            int x = i & 15, z = i >> 4, color = colors[i] & 63, shade = color == WATER ? depth(depths[i], x + z) : slope(left + x, top + z, z > 0 || painted(cx, cz - 1));
            file.put(base[0] + spot(0, left + x, top + z), (byte) (color << 2 | shade));
        }
        halve(left, top);
        if (painted(cx, cz + 1)) {
            for (int x = left; x < left + 16; x++) {
                int at = base[0] + spot(0, x, top + 16), color = file.get(at) >> 2 & 63;
                if (color != WATER) file.put(at, (byte) (color << 2 | slope(x, top + 16, true)));
            }
            halve(left, top + 16);
        }
        int bit = cz * WIDE + cx;
        file.put(MASK + (bit >> 3), (byte) (file.get(MASK + (bit >> 3)) | 1 << (bit & 7)));
        seen[bit] = true;
        count((cz >> 4) * GRID.columns() + (cx >> 4));
        if ((cz & 15) == 15 && painted(cx, cz + 1)) count((cz + 1 >> 4) * GRID.columns() + (cx >> 4));
        changed(cx, cz, cx, cz);
    }

    private static int depth(int blocks, int odd) {
        double deep = blocks * .1 + (odd & 1) * .2;
        return deep < .5 ? HIGH : deep > .9 ? LOW : NORMAL;
    }

    private int slope(int x, int z, boolean known) {
        if (!known) return NORMAL;
        byte rise = (byte) (file.get(heights + spot(0, x, z)) - file.get(heights + spot(0, x, z - 1)));
        return rise > 0 ? HIGH : rise < 0 ? LOW : NORMAL;
    }

    private int pixel(int level, int x, int z) {
        int at = spot(level, x, z);
        return level > 0 ? file.getInt(base[level] + at * 4) : palette[file.get(base[0] + at) & 255];
    }

    private void halve(int left, int top) {
        for (int level = 1; level < GRID.levels(); level++) {
            int side = 16 >> level, x0 = left >> level, z0 = top >> level;
            for (int z = z0; z < z0 + side; z++) for (int x = x0; x < x0 + side; x++) {
                int a = pixel(level - 1, x * 2, z * 2), b = pixel(level - 1, x * 2 + 1, z * 2), c = pixel(level - 1, x * 2, z * 2 + 1), d = pixel(level - 1, x * 2 + 1, z * 2 + 1), out = 0, seen = 0;
                for (int one : new int[] {a, b, c, d}) if (one >>> 24 != 0) seen++;
                for (int shift = 0; shift < 24 && seen > 0; shift += 8) {
                    int sum = 0;
                    if (a >>> 24 != 0) sum += a >> shift & 255;
                    if (b >>> 24 != 0) sum += b >> shift & 255;
                    if (c >>> 24 != 0) sum += c >> shift & 255;
                    if (d >>> 24 != 0) sum += d >> shift & 255;
                    out |= (sum + seen / 2) / seen << shift;
                }
                file.putInt(base[level] + spot(level, x, z) * 4, seen == 0 ? 0 : out | 0xFF000000);
            }
        }
    }

    @Override
    public void read(int level, int column, int row, ByteBuffer out) {
        for (int i = 0; i < BYTES; i += 8) out.putLong(i, 0);
        under(level, column, row, 0, out);
    }

    void under(int level, int column, int row, int down, ByteBuffer out) {
        out.clear().order(ByteOrder.LITTLE_ENDIAN);
        int step = 16 >> level, chunks = SIDE / step, lower = down * SIDE >> level;
        int cx = column * chunks, cz = row * chunks - down * 16;
        for (int z = 0; z < chunks; z++) for (int x = 0; x < chunks; x++) {
            if (!painted(cx + x, cz + z)) continue;
            int corner = (cz + z) * (WIDE + 1) + cx + x, a = solid[corner] & 255, b = solid[corner + 1] & 255, c = solid[corner + WIDE + 1] & 255, d = solid[corner + WIDE + 2] & 255;
            for (int j = 0; j < step; j++) for (int i = 0; i < step; i++) {
                int px = x * step + i, pz = z * step + j, at = (pz << 8 | px) * 4, above = out.getInt(at), over = above >>> 24, u = 2 * i + 1, v = 2 * j + 1, all = 2 * step;
                if (over == 255) continue;
                int alpha = ((a * (all - u) + b * u) * (all - v) + (c * (all - u) + d * u) * v) / (all * all), pixel = pixel(level, column * SIDE + px, row * SIDE + pz - lower);
                out.putInt(at, over == 0 ? pixel & 0xFFFFFF | alpha << 24 : over(above, pixel, alpha));
            }
        }
    }

    private static int over(int above, int below, int alpha) {
        int top = above >>> 24, rest = alpha * (255 - top) / 255, all = top + rest, out = all << 24;
        for (int shift = 0; shift < 24; shift += 8) out |= ((above >> shift & 255) * top + (below >> shift & 255) * rest) / all << shift;
        return out;
    }

    public void forget() {
        alone(() -> {
            wipe();
            follow();
        });
    }

    private void wipe() {
        file.putInt(FORGETTING, 1);
        byte[] empty = new byte[SIDE];
        for (int level = 0; level < GRID.levels(); level++) for (int row = 0; row < GRID.rows(level); row++) for (int column = 0; column < GRID.columns(level); column++) {
            if (!touched(level, column, row)) continue;
            int size = level == 0 ? PIXELS : BYTES, from = base[level] + (row * GRID.columns(level) + column) * size;
            for (int at = 0; at < size; at += SIDE) {
                file.put(from + at, empty);
                if (level == 0) file.put(from - base[0] + heights + at, empty);
            }
        }
        for (int at = 0; at < WIDE * TALL / 8; at++) file.put(MASK + at, (byte) 0);
        for (int at = 0; at < WIDE * TALL; at++) if (file.getShort(lows + at * 2) != 0) file.putShort(lows + at * 2, (short) 0);
        for (int tile = 0; tile < known.length; tile++) if (file.getInt(COUNTS + tile * 4) != 0) file.putInt(COUNTS + tile * 4, Math.max(1, file.getInt(COUNTS + tile * 4) + 1));
        file.putInt(FORGETTING, 0);
    }

    private boolean touched(int level, int column, int row) {
        for (int z = row << level; z < Math.min(GRID.rows(), row + 1 << level); z++) for (int x = column << level; x < Math.min(GRID.columns(), column + 1 << level); x++)
            if (file.getInt(COUNTS + (z * GRID.columns() + x) * 4) != 0) return true;
        return false;
    }
}
