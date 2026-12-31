package odyssey.platform;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.GpuQueryPool;
import java.util.OptionalLong;

public final class Stopwatch {
    public static final long[] SPENT = new long[SkyGpu.PASSES + 1];
    public static final int[] RUNS = new int[SkyGpu.PASSES + 1];
    private static final int[] KINDS = new int[SkyGpu.PASSES + 1];
    private static GpuQueryPool pool;
    private static int laps;
    private static boolean running;

    private Stopwatch() {}

    public static long frame() {
        long total = pool == null ? 0 : read();
        if (total < 0) return -1;
        if (pool != null) pool.close();
        pool = RenderSystem.getDevice().createTimestampQueryPool(KINDS.length * 2);
        laps = 0;
        running = true;
        return total;
    }

    private static long read() {
        long total = 0;
        long[] spent = new long[laps];
        for (int i = 0; i < laps; i++) {
            OptionalLong from = pool.getValue(i * 2), to = pool.getValue(i * 2 + 1);
            if (from.isEmpty() || to.isEmpty()) return -1;
            total += spent[i] = to.getAsLong() - from.getAsLong();
        }
        for (int i = 0; i < laps; i++) {
            SPENT[KINDS[i]] += spent[i];
            RUNS[KINDS[i]]++;
        }
        return total;
    }

    public static void begin(int kind) {
        if (!running) return;
        KINDS[laps] = kind;
        RenderSystem.getDevice().createCommandEncoder().writeTimestamp(pool, laps * 2);
    }

    public static void end() {
        if (running) RenderSystem.getDevice().createCommandEncoder().writeTimestamp(pool, laps++ * 2 + 1);
    }

    public static void rest() { running = false; }

    public static void close() {
        if (pool != null) pool.close();
        pool = null;
        running = false;
    }
}
