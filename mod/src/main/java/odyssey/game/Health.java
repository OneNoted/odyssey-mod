package odyssey.game;

import net.fabricmc.loader.api.FabricLoader;
import odyssey.platform.Gpu;
import odyssey.ui.Streak;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class Health {
    public static final Logger LOG = LoggerFactory.getLogger(odyssey.Brand.ID);
    private static final String REPLACED = "VulkanMod draws one shape where we need many";
    private static final Streak REFUSED = new Streak();
    private static boolean checked, broken, proving;
    private static String reason = "";

    private Health() {}

    public static boolean ready(boolean reaches) {
        if (checked) return !broken;
        checked = true;
        broken = false;
        if (replaced()) plain(REPLACED);
        else if (!reaches) plain("the hook into the draw list did not apply");
        else if (Gpu.missing() != null) plain("the hook into the " + Gpu.missing() + " did not apply");
        else compile(1);
        return !broken;
    }

    static boolean compile(int layers) {
        for (int step = 0; step < layers + Gpu.PASSES; step++) if (!compileStep(step)) return false;
        return true;
    }

    static boolean replaced() { return FabricLoader.getInstance().isModLoaded("vulkanmod"); }

    static boolean compileStep(int step) {
        if (replaced()) {
            plain(REPLACED);
            return false;
        }
        try {
            if (Gpu.compile(step, step - Gpu.PASSES)) return true;
        } catch (RuntimeException failed) {
            LOG.error("The shader failed", failed);
        }
        plain("the shader did not compile");
        return false;
    }

    public static void plain(String why) {
        broken = checked = true;
        proving = false;
        if (!why.equals(reason)) LOG.warn("Using the simple look: {}.", reason = why);
    }

    public static void refused(RuntimeException broken) {
        if (REFUSED.starts(System.nanoTime())) LOG.error("The graphics card refused our data, so this frame is left out", broken);
        if (REFUSED.lasts()) plain("the graphics card refused our data");
    }

    public static void recheck() {
        checked = false;
        proving = true;
    }

    static boolean proving() { return proving && !broken; }

    static void proven(int pixels) {
        if (pixels == 0) plain("the shader compiled but drew no pixels");
        else reason = "";
    }

    static void asked() { proving = false; }

    public static String reason() { return broken ? reason : ""; }
}
