package odyssey.platform;

import com.mojang.blaze3d.systems.GpuQuery;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.OptionalLong;

public final class Stopwatch {
    public static final long[] SPENT = new long[SkyGpu.PASSES + 1];
    public static final int[] RUNS = new int[SkyGpu.PASSES + 1];
    private static final int[] KINDS = new int[SkyGpu.PASSES + 1];
    private static final GpuQuery[] QUERIES = new GpuQuery[SkyGpu.PASSES + 1];
    private static int laps;
    private static boolean running, busy;

    private Stopwatch() {}

    public static long frame() {
        long total = read();
        if (total < 0) return -1;
        clear();
        running = !busy;
        return busy ? -1 : total;
    }

    private static long read() {
        long total = 0;
        long[] spent = new long[laps];
        for (int i = 0; i < laps; i++) {
            OptionalLong value = QUERIES[i].getValue();
            if (value.isEmpty()) return -1;
            total += spent[i] = value.getAsLong();
        }
        for (int i = 0; i < laps; i++) {
            SPENT[KINDS[i]] += spent[i];
            RUNS[KINDS[i]]++;
        }
        return total;
    }

    public static void begin(int kind) {
        if (!running) return;
        try {
            KINDS[laps] = kind;
            QUERIES[laps] = RenderSystem.getDevice().createCommandEncoder().timerQueryBegin();
        } catch (IllegalStateException taken) {
            busy = true;
            running = false;
        }
    }

    public static void end() {
        if (running) RenderSystem.getDevice().createCommandEncoder().timerQueryEnd(QUERIES[laps++]);
    }

    public static void rest() { running = false; }

    private static void clear() {
        for (int i = 0; i < laps; i++) QUERIES[i].close();
        laps = 0;
    }

    public static void close() {
        clear();
        running = busy = false;
    }
}
