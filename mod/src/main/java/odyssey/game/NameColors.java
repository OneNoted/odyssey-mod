package odyssey.game;

import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import odyssey.chat.Lines;
import odyssey.chat.NameShades;
import odyssey.settings.Settings;

public final class NameColors {
    private static final NameShades shades = new NameShades();

    private NameColors() {}

    static Style style(Style base, Lines.Shade shade) {
        var ink = TextColor.fromRgb(shade.rgb(0));
        if (shade.colors().size() > 1) shades.put(ink, shade);
        return base.withColor((TextColor) null).withColor(ink);
    }

    static void clear() {
        shades.clear();
    }

    public static int draw(int original, TextColor ink) {
        var shade = shades.get(ink);
        if (shade == null || !Settings.MOTION.get() || !Settings.NAME_MOTION.get() || !Settings.ROLE_COLORS.get()) return original;
        double phase = Math.floorMod(System.nanoTime() / 1000000, 8000) / 4000.0;
        return original & 0xff000000 | shade.rgb(phase);
    }
}
