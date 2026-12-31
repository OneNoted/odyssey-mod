package odyssey.map;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import odyssey.lookup.Positions;
import odyssey.settings.Saver;

public final class Places {
    private static final int CELL = 5, MAGIC = 0x504C4143;
    private static final long WEEK = 7 * 86_400_000L;
    private final long[] all;

    public Places(int... positions) {
        all = IntStream.range(0, positions.length / 3).mapToLong(i -> pack(positions[i * 3], positions[i * 3 + 1], positions[i * 3 + 2])).sorted().distinct().toArray();
    }

    public static Places load(Path file, Path lookup, String agent, Consumer<String> problems) {
        int[] kept = read(file);
        try {
            if (kept.length > 0 && Files.getLastModifiedTime(file).toMillis() > System.currentTimeMillis() - WEEK) return new Places(kept);
        } catch (IOException gone) {
            kept = new int[0];
        }
        try {
            int[] fresh = Files.exists(lookup) ? stored(lookup, agent) : Positions.fetched(agent);
            try {
                write(file, fresh);
            } catch (IOException unsaved) {
                problems.accept("Could not keep the list of places: " + unsaved.getMessage());
            }
            return new Places(fresh);
        } catch (IOException | RuntimeException failed) {
            if (kept.length > 0) return new Places(kept);
            problems.accept("Land is not painted, because Wynncraft's list of places is not available: " + failed.getMessage());
            return null;
        }
    }

    private static int[] stored(Path lookup, String agent) throws IOException {
        try {
            return Positions.stored(lookup);
        } catch (IOException broken) {
            return Positions.fetched(agent);
        }
    }

    private static int[] read(Path file) {
        try {
            IntBuffer in = ByteBuffer.wrap(Files.readAllBytes(file)).asIntBuffer();
            if (in.remaining() < 1 || in.get() != MAGIC || in.remaining() % 3 != 0) return new int[0];
            int[] out = new int[in.remaining()];
            in.get(out);
            return out;
        } catch (IOException none) {
            return new int[0];
        }
    }

    private static void write(Path file, int[] positions) throws IOException {
        ByteBuffer out = ByteBuffer.allocate(4 + positions.length * 4).putInt(MAGIC);
        for (int one : positions) out.putInt(one);
        Saver.write(file, stream -> stream.write(out.array()));
    }

    private static long cell(int x, int z) { return (long) (x + 0x8000 & 0xFFFF) << 48 | (long) (z + 0x8000 & 0xFFFF) << 32; }
    private static long pack(int x, int y, int z) { return cell(x >> CELL, z >> CELL) | (x & 31L) << 27 | (z & 31) << 22 | Math.clamp(y + 1024, 0, 0x3FFFFF); }

    public int size() { return all.length; }

    long near(double x, double y, double z, int reach, int height) {
        int cx = (int) Math.floor(x), cz = (int) Math.floor(z);
        for (int i = cx - reach >> CELL; i <= cx + reach >> CELL; i++) for (int j = cz - reach >> CELL; j <= cz + reach >> CELL; j++) {
            long from = cell(i, j);
            int at = Arrays.binarySearch(all, from);
            for (at = at < 0 ? -at - 1 : at; at < all.length && (all[at] ^ from) >>> 32 == 0; at++) {
                int low = (int) all[at], px = (i << CELL) + (low >>> 27), pz = (j << CELL) + (low >>> 22 & 31), py = (low & 0x3FFFFF) - 1024;
                if (Math.abs(px - x) <= reach && Math.abs(pz - z) <= reach && Math.abs(py - y) <= height) return (long) px << 32 | pz & 0xFFFFFFFFL;
            }
        }
        return Long.MIN_VALUE;
    }
}
