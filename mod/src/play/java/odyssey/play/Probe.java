package odyssey.play;

import java.lang.reflect.Array;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import odyssey.game.Health;
import odyssey.game.Stage;
import odyssey.platform.Client;
import odyssey.platform.Gpu;

public final class Probe {
    public static boolean on, hookless, unhooked;
    public static int exposed, refused, refusals, rebuilt;
    public static long longest, open;
    public static String refusing = "";
    private static long sky, compile;

    private Probe() {}

    public static void sky(boolean starts) {
        if (starts) sky = System.nanoTime();
        else if (on) longest = Math.max(longest, System.nanoTime() - sky);
    }

    public static void compile(boolean starts) {
        boolean playing = Minecraft.getInstance().player != null && !Client.loading() && !(Client.shown() instanceof LevelLoadingScreen);
        if (!playing) return;
        if (starts) {
            exposed++;
            compile = System.nanoTime();
        } else open = Math.max(open, System.nanoTime() - compile);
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
