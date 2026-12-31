package odyssey.play;

import com.sun.management.ThreadMXBean;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Array;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import odyssey.game.Health;
import odyssey.game.Stage;
import odyssey.platform.Client;
import odyssey.platform.Gpu;

public final class Probe {
    public static final int OURS = 0, GAME = 1, MAP = 2, HUD = 3, COMPILE = 4, SKY = 5;
    private static final ThreadMXBean THREADS = (ThreadMXBean) ManagementFactory.getThreadMXBean();
    private static final int KINDS = 6, DEEP = 8;
    public static final long[] BYTES = new long[KINDS], NANOS = new long[KINDS], CALLS = new long[KINDS], FRAMES = new long[1 << 16], SENT = new long[1 << 16];
    private static final long[] ALLOCATED = new long[DEEP], STARTED = new long[DEEP];
    private static final int[] OPEN = new int[DEEP];
    public static boolean on, once, hookless, unhooked;
    public static int frames, exposed, refused, refusals, rebuilt, rested;
    public static long worst, longest, open;
    public static String refusing = "", at = "";
    private static int depth;
    private static long nested, sent, mark;
    private static boolean playing;

    private Probe() {}

    private static boolean idle(int kind) { return !on && kind != COMPILE; }

    public static void begin(int kind) {
        if (idle(kind) || depth == DEEP) return;
        OPEN[depth] = kind;
        STARTED[depth] = System.nanoTime();
        ALLOCATED[depth++] = THREADS.getCurrentThreadAllocatedBytes();
    }

    public static void end(int kind) {
        if (idle(kind) || depth == 0) return;
        long bytes = THREADS.getCurrentThreadAllocatedBytes() - ALLOCATED[--depth], nanos = System.nanoTime() - STARTED[depth];
        BYTES[kind] += bytes;
        NANOS[kind] += nanos;
        CALLS[kind]++;
        if (kind == COMPILE && playing) open = Math.max(open, nanos);
        if (kind == SKY) longest = Math.max(longest, nanos);
        if (kind == SKY && nanos > 4_000_000) Health.LOG.info("[play] {} took {} ms after {} calls", at, nanos / 100_000 / 10.0, CALLS[SKY]);
        if (kind == GAME) nested += bytes;
        if (kind == OURS) frame(bytes);
        if (depth == 0) return;
        BYTES[OPEN[depth - 1]] -= bytes;
        NANOS[OPEN[depth - 1]] -= nanos;
    }

    private static void frame(long bytes) {
        boolean first = CALLS[OURS] % 2 == 1;
        if (first) frames = Math.min(frames + 1, FRAMES.length - 1);
        FRAMES[frames] = (first ? 0 : FRAMES[frames]) + bytes - nested;
        SENT[frames] = Gpu.sent - sent;
        nested = 0;
        if (first) return;
        worst = Math.max(worst, NANOS[OURS] - mark);
        mark = NANOS[OURS];
        sent = Gpu.sent;
        if (once && CALLS[OURS] == 2) on = false;
    }

    public static void reset() {
        depth = frames = 0;
        worst = mark = nested = longest = 0;
        for (long[] all : new long[][] {BYTES, NANOS, CALLS}) Arrays.fill(all, 0);
    }

    public static void rest(boolean starts) {
        if (starts) reset();
        once = false;
        on = starts;
        rested = (int) CALLS[HUD];
    }

    public static double each() { return (BYTES[HUD] + BYTES[OURS]) / (double) Math.max(1, rested); }

    public static void compiles() {
        playing = Minecraft.getInstance().player != null && !Client.loading() && !(Client.shown() instanceof LevelLoadingScreen);
        if (playing) exposed++;
    }

    public static void empty(int surface) {
        for (String name : new String[] {"QUADS", "FRAMES"}) Array.set(Secret.get(Gpu.class, null, name), surface, null);
        Stage.at(surface).ui().invalidate();
    }

    public static void unhook() {
        Secret.set(Gpu.class, "draws", false);
        hookless = true;
        Health.recheck();
    }

    public static void refuse(String where) {
        if (!refusing.equals(where) || refusals == 0) return;
        refusals--;
        refused++;
        throw new IllegalStateException("refused by the script");
    }
}
