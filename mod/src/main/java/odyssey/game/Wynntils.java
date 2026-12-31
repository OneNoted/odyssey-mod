package odyssey.game;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import odyssey.hud.Box;
import odyssey.hud.Other;

final class Wynntils {
    private static boolean usable = FabricLoader.getInstance().isModLoaded("wynntils");
    private static boolean told;
    private static Object manager;
    private static final int MOST = 8;
    private static MethodHandle all, on, drawn, name;
    private static MethodHandle[] sides;

    private Wynntils() {}

    static void overlays(List<Other> out, int scale, int screen) {
        if (!usable) return;
        try {
            if (manager == null) find();
            int seen = 0, before = out.size();
            for (Object overlay : (Collection<?>) all.invoke(manager)) {
                seen++;
                if (!(boolean) on.invoke(manager, overlay) || !(boolean) drawn.invoke(overlay)) continue;
                int[] box = new int[4];
                for (int i = 0; i < 4; i++) box[i] = Math.round((float) sides[i].invoke(overlay) * scale);
                if (box[2] > 0 && box[3] > 0 && box[2] * box[3] < screen / MOST) out.add(new Other("Wynntils: " + name.invoke(overlay), new Box(box[0], box[1], box[2], box[3])));
            }
            if (!told) Health.LOG.info("Wynntils has {} overlays, {} of them are in the way now.", seen, out.size() - before);
            told = true;
        } catch (Throwable changed) {
            usable = false;
            Health.LOG.warn("Wynntils changed, so the HUD can't see its overlays: {}", changed.toString());
        }
    }

    private static void find() throws ReflectiveOperationException {
        MethodHandles.Lookup lookup = MethodHandles.publicLookup();
        Class<?> overlay = Class.forName("com.wynntils.core.consumers.overlays.Overlay");
        Object found = Class.forName("com.wynntils.core.components.Managers").getField("Overlay").get(null);
        all = lookup.unreflect(found.getClass().getMethod("getOverlays"));
        on = lookup.findVirtual(found.getClass(), "isEnabled", MethodType.methodType(boolean.class, overlay));
        Method shows = overlay.getDeclaredMethod("isRendered");
        shows.setAccessible(true);
        drawn = MethodHandles.lookup().unreflect(shows);
        sides = new MethodHandle[4];
        String[] names = {"getRenderX", "getRenderY", "getWidth", "getHeight"};
        for (int i = 0; i < 4; i++) sides[i] = lookup.findVirtual(overlay, names[i], MethodType.methodType(float.class));
        name = lookup.unreflect(overlay.getMethod("getTranslatedName"));
        manager = found;
    }
}
