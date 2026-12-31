package odyssey.play;

import com.sun.management.ThreadMXBean;
import java.lang.management.ManagementFactory;

public final class Probe {
    public static String refusing = "";
    public static boolean hookless;
    public static int refused, refusals, rebuilt;

    public static void empty(int surface) {
        try {
            for (String name : new String[] {"QUADS", "FRAMES"}) {
                var held = odyssey.platform.Gpu.class.getDeclaredField(name);
                held.setAccessible(true);
                java.lang.reflect.Array.set(held.get(null), surface, null);
            }
        } catch (ReflectiveOperationException missing) {
            throw new AssertionError(missing);
        }
        odyssey.game.Stage.at(surface).ui().invalidate();
    }

    public static void unhook() {
        try {
            var draws = odyssey.platform.Gpu.class.getDeclaredField("draws");
            draws.setAccessible(true);
            draws.setBoolean(null, false);
        } catch (ReflectiveOperationException missing) {
            throw new AssertionError(missing);
        }
        hookless = true;
        odyssey.game.Health.recheck();
    }

    public static void refuse(String where) {
        if (!refusing.equals(where) || refusals == 0) return;
        refusals--;
        refused++;
        throw new IllegalStateException("refused by the script");
    }

    public static final int OURS = 0, GAME = 1, BLANK = 2, CHAT = 3, START = 4, WARM = 5, MAP = 6, GUI = 7, GLUE = 8, COMPILE = 9, SKY = 10;
    private static final ThreadMXBean THREADS = (ThreadMXBean) ManagementFactory.getThreadMXBean();
    public static final long[] BYTES = new long[11], NANOS = new long[11], CALLS = new long[11];
    private static final long[] ALLOCATED = new long[8], STARTED = new long[8], WORKED = new long[8];
    private static final int[] KINDS = new int[8];
    private static int depth;
    private static long nested, sent, collected, inner, worstNanos;
    public static final long[] FRAMES = new long[1 << 16], SENT = new long[1 << 16];
    public static boolean unhooked;
    public static java.util.Map<String, Integer> why;
    public static boolean on, once, plainItems;
    public static long glue, icons;
    public static int frames;
    public static String at = "", part = "", slowPart = "";
    private static final long[][] TIMES = new long[2][1 << 15];
    private static final int[] TIMED = new int[2];
    private static long guiFrom;
    private static double sink;
    public static long keys, slowest, slowestCompile, longest, longestWork, late;
    public static long worst, busy, open;
    public static int shaders, exposed;
    private static boolean outside;
    private static long mark;

    private Probe() {}

    public static void begin(int kind) {
        if (!on && kind != START && kind != WARM && kind != MAP && kind != COMPILE || depth == 8) return;
        KINDS[depth] = kind;
        if (kind == SKY) inner = worstNanos = 0;
        WORKED[depth] = THREADS.getCurrentThreadCpuTime();
        STARTED[depth] = System.nanoTime();
        ALLOCATED[depth++] = THREADS.getCurrentThreadAllocatedBytes();
    }

    public static void shader(boolean compiles) {
        outside = net.minecraft.client.Minecraft.getInstance().player != null && !odyssey.platform.Client.loading() && !(odyssey.platform.Client.shown() instanceof net.minecraft.client.gui.screens.LevelLoadingScreen);
        if (compiles) shaders++;
        if (outside) exposed++;
    }

    public static void end(int kind) {
        if (!on && kind != START && kind != WARM && kind != MAP && kind != COMPILE || depth == 0) return;
        long bytes = THREADS.getCurrentThreadAllocatedBytes() - ALLOCATED[--depth], nanos = System.nanoTime() - STARTED[depth];
        if (kind == OURS) busy += THREADS.getCurrentThreadCpuTime() - WORKED[depth];
        BYTES[kind] += bytes;
        NANOS[kind] += nanos;
        CALLS[kind]++;
        if (kind == GLUE) glue = Math.max(glue, nanos);
        if (kind == GAME) icons = Math.max(icons, nanos);
        if (kind == GAME) inner += nanos;
        if (kind == GAME && nanos > worstNanos) {
            worstNanos = nanos;
            slowPart = part;
        }
        if (kind == WARM) slowest = Math.max(slowest, nanos);
        if (kind == COMPILE) {
            slowestCompile = Math.max(slowestCompile, nanos);
            if (outside) open = Math.max(open, nanos);
            if (nanos > 500_000) odyssey.game.Health.LOG.info("[play] {} took {} ms, on screen: {}", at, nanos / 100_000 / 10.0, odyssey.platform.Client.shown() == null ? "the game" : odyssey.platform.Client.shown().getClass().getSimpleName());
        }
        if (kind == SKY) longest = Math.max(longest, nanos);
        if (kind == SKY && nanos > 4_000_000) odyssey.game.Health.LOG.info("[play] {} took {} ms, {} ms of it in the game's calls (longest: {} with {} ms), {} ms on the processor, after {} calls, {} ms of garbage collection", at, nanos / 100_000 / 10.0, inner / 100_000 / 10.0, slowPart, worstNanos / 100_000 / 10.0, (THREADS.getCurrentThreadCpuTime() - WORKED[depth]) / 100_000 / 10.0, CALLS[SKY], collected() - collected);
        if (kind == SKY) longestWork = Math.max(longestWork, THREADS.getCurrentThreadCpuTime() - WORKED[depth]);
        if (kind == SKY && nanos > 4_000_000) late++;
        if (kind == OURS) {
            if (CALLS[kind] % 2 == 0) {
                worst = Math.max(worst, NANOS[kind] - mark);
                mark = NANOS[kind];
            }
            if (CALLS[kind] % 2 == 1) frames = Math.min(frames + 1, FRAMES.length - 1);
            FRAMES[frames] = CALLS[kind] % 2 == 1 ? bytes - nested : FRAMES[frames] + bytes - nested;
            nested = 0;
            SENT[frames] = odyssey.platform.Gpu.sent - sent;
            if (CALLS[kind] % 2 == 0) sent = odyssey.platform.Gpu.sent;
            if (once && CALLS[kind] == 2) on = false;
        } else if (kind == GAME) nested += bytes;
        if (depth == 0) return;
        BYTES[KINDS[depth - 1]] -= bytes;
        NANOS[KINDS[depth - 1]] -= nanos;
    }

    private static long collected() { return ManagementFactory.getGarbageCollectorMXBeans().stream().mapToLong(java.lang.management.GarbageCollectorMXBean::getCollectionTime).sum(); }

    public static void loadKeys() {
        long from = System.nanoTime();
        new net.minecraft.client.KeyMapping("play.unused", com.mojang.blaze3d.platform.InputConstants.UNKNOWN.getValue(), net.minecraft.client.KeyMapping.Category.MISC);
        keys = System.nanoTime() - from;
    }

    public static void blank() {}

    public static void frame() {
        if (!on) return;
        long from = System.nanoTime();
        for (int i = 0; i < 4000; i++) sink += Math.sin(i + sink);
        time(0, System.nanoTime() - from);
    }

    public static void gui(boolean begins) {
        if (!on) return;
        if (begins) guiFrom = System.nanoTime();
        else time(1, System.nanoTime() - guiFrom);
    }

    private static void time(int kind, long nanos) { if (TIMED[kind] < TIMES[kind].length) TIMES[kind][TIMED[kind]++] = nanos; }

    public static int drawn() { return TIMED[0]; }

    public static String compared() {
        StringBuilder out = new StringBuilder();
        for (int kind = 0; kind < 2; kind++) {
            long[] all = java.util.Arrays.copyOf(TIMES[kind], TIMED[kind]);
            java.util.Arrays.sort(all);
            long two = java.util.Arrays.stream(all).filter(t -> t > 2_000_000).count(), four = java.util.Arrays.stream(all).filter(t -> t > 4_000_000).count();
            out.append(kind == 0 ? "a fixed calculation" : "; the game's own gui rendering").append(": %d times, middle %.3f ms, longest %.2f ms, %d over 2 ms, %d over 4 ms".formatted(all.length, all.length == 0 ? 0 : all[all.length / 2] / 1e6, all.length == 0 ? 0 : all[all.length - 1] / 1e6, two, four));
        }
        return out.toString();
    }

    public static void reset() {
        depth = frames = 0;
        TIMED[0] = TIMED[1] = 0;
        collected = collected();
        busy = worst = mark = nested = longest = longestWork = late = 0;
        for (long[] all : new long[][] {BYTES, NANOS, CALLS}) for (int kind : new int[] {OURS, GAME, BLANK, CHAT, GUI, GLUE, SKY}) all[kind] = 0;
    }
}
