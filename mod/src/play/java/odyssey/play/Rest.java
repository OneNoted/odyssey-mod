package odyssey.play;

import com.sun.management.ThreadMXBean;
import java.lang.management.ManagementFactory;
import java.util.Arrays;
import odyssey.game.Overhead;
import odyssey.game.Stage;
import net.minecraft.client.multiplayer.ServerData;

public final class Rest {
    private static final ThreadMXBean THREADS = (ThreadMXBean) ManagementFactory.getThreadMXBean();
    private static final long[] BYTES = new long[1 << 14], NANOS = new long[1 << 14];
    public static volatile ServerData address;
    private static long bytes, nanos, game;
    private static int count;
    private static boolean on;

    private Rest() {}

    public static void begin() {
        if (!on) return;
        game = Probe.BYTES[Probe.GAME];
        nanos = System.nanoTime();
        bytes = THREADS.getCurrentThreadAllocatedBytes();
    }

    public static void end() {
        if (!on || count == BYTES.length) return;
        BYTES[count] = THREADS.getCurrentThreadAllocatedBytes() - bytes - (Probe.BYTES[Probe.GAME] - game);
        NANOS[count++] = System.nanoTime() - nanos;
    }

    static void play(Run run) {
        run.overhead();
        for (String name : new String[] {"everywhere", "play.wynncraft.com", "other.example.org"}) {
            boolean asked = name.contains(".");
            run.game.runOnClient(mc -> {
                Overhead.everywhere = !asked;
                address = asked ? new ServerData("Rest", name, ServerData.Type.OTHER) : null;
            });
            for (int i = 0; i < 160; i++) {
                int at = i;
                run.game.runOnClient(mc -> mc.player.setYRot(at < 120 ? at * 6 : 0));
                run.game.waitTick();
            }
            run.game.runOnClient(mc -> {
                Probe.reset();
                Probe.once = false;
                count = 0;
                Probe.on = on = true;
            });
            float clock = run.game.computeOnClient(mc -> Stage.hud().ui().now());
            run.game.waitTicks(120);
            run.game.runOnClient(mc -> Probe.on = on = false);
            boolean drawn = run.game.computeOnClient(mc -> Stage.hud().ui().now() > clock);
            long[] b = Arrays.copyOfRange(BYTES, 2, Math.max(3, count)), t = Arrays.copyOfRange(NANOS, 2, Math.max(3, count));
            Arrays.sort(t);
            double each = Arrays.stream(b).sum() / (double) b.length;
            Run.say("rest %s: %.1f us and %.1f bytes a frame, %s, %d frames, at most %d bytes in one".formatted(name, t[t.length / 2] / 1e3, each, drawn ? "drawn" : "not drawn", b.length, Arrays.stream(b).max().orElse(0)));
            run.check("the HUD is " + (name.startsWith("other") ? "not drawn" : "drawn") + " with " + name, () -> drawn != name.startsWith("other"));
            run.check("a resting HUD allocates next to nothing with " + name, () -> each < 64);
        }
        address = null;
    }
}
