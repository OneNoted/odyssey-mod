package odyssey.game;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import odyssey.hud.Box;
import odyssey.hud.Other;

final class Sequoia {
    private static final int MOST = 3, GAP = 6;
    private static boolean usable = FabricLoader.getInstance().isModLoaded("seq");
    private static boolean seen = usable;
    private static MethodHandle popups, idle, place, metrics, wide, high, ratio;
    private static MethodHandle[] sides;

    private Sequoia() {}

    static void popups(List<Box> out) {
        if (!usable) return;
        try {
            if (popups == null) find();
            if ((boolean) idle.invoke(popups.invoke())) return;
            Object now = metrics.invoke();
            Object home = place.invoke((float) wide.invoke(now), (float) high.invoke(now));
            float dot = (float) ratio.invoke(now);
            int[] box = new int[4];
            for (int i = 0; i < 4; i++) box[i] = Math.round((float) sides[i].invoke(home) * dot);
            out.add(new Box(box[0], box[1], box[2], MOST * (box[3] + Math.round(GAP * dot))));
        } catch (Throwable changed) {
            usable = false;
            Health.LOG.warn("The Sequoia mod changed, so our pop-ups can't step aside for its own: {}", changed.toString());
        }
    }

    static void pieces(List<Other> out, int width, int height) {
        if (!seen) return;
        try {
            Class<?> piece = Class.forName("com.seqwawa.seq.ui.HudPiece");
            Object metrics = open(Class.forName("com.seqwawa.seq.utils.rendering.MinecraftUiRenderer"), "metrics").invoke(null);
            float pixel = (float) open(metrics.getClass(), "pixelRatio").invoke(metrics);
            for (Object one : (List<?>) open(piece, "all").invoke(null)) {
                if (!(boolean) open(piece, "visible").invoke(one)) continue;
                Object bounds = open(piece, "bounds", float.class, float.class).invoke(one, width / pixel, height / pixel);
                int[] box = new int[4];
                String[] sides = {"x", "y", "width", "height"};
                for (int i = 0; i < 4; i++) box[i] = Math.round((float) open(bounds.getClass(), sides[i]).invoke(bounds) * pixel);
                var name = piece.getDeclaredField("name");
                name.setAccessible(true);
                out.add(new Other("Sequoia: " + name.get(one), new Box(box[0], box[1], box[2], box[3])));
            }
        } catch (ReflectiveOperationException | RuntimeException changed) {
            seen = false;
            Health.LOG.warn("The Sequoia mod changed, so the HUD can't see its elements: {}", changed.toString());
        }
    }

    private static Method open(Class<?> type, String name, Class<?>... takes) throws ReflectiveOperationException {
        Method found = type.getDeclaredMethod(name, takes);
        found.setAccessible(true);
        return found;
    }

    private static void find() throws ReflectiveOperationException {
        MethodHandles.Lookup lookup = MethodHandles.publicLookup();
        Class<?> overlay = Class.forName("com.seqwawa.seq.ui.unlock.UnlockOverlay"), bounds = Class.forName("com.seqwawa.seq.ui.UiBounds"), sizes = Class.forName("com.seqwawa.seq.utils.rendering.UiRenderMetrics");
        MethodType number = MethodType.methodType(float.class);
        idle = lookup.findVirtual(overlay, "isIdle", MethodType.methodType(boolean.class));
        place = lookup.findStatic(overlay, "toastBounds", MethodType.methodType(bounds, float.class, float.class));
        metrics = lookup.findStatic(Class.forName("com.seqwawa.seq.utils.rendering.MinecraftUiRenderer"), "metrics", MethodType.methodType(sizes));
        wide = lookup.findVirtual(sizes, "width", number);
        high = lookup.findVirtual(sizes, "height", number);
        ratio = lookup.findVirtual(sizes, "pixelRatio", number);
        sides = new MethodHandle[4];
        String[] names = {"x", "y", "width", "height"};
        for (int i = 0; i < 4; i++) sides[i] = lookup.findVirtual(bounds, names[i], number);
        popups = lookup.findStatic(overlay, "getInstance", MethodType.methodType(overlay));
    }
}
