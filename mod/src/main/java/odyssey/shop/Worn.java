package odyssey.shop;

import static odyssey.ui.Color.alpha;

import java.util.Map;
import odyssey.shop.Looks.Look;
import odyssey.ui.Paint;
import odyssey.ui.Theme;
import odyssey.ui.Type;

public record Worn(Look name, Look accent, Look frame, Look title) {
    public static final Worn NOTHING = new Worn(null, null, null, null);

    public static Worn of(Map<String, String> look) {
        return look.isEmpty() ? NOTHING : new Worn(Looks.find(look.get("name")), Looks.find(look.get("accent")), Looks.find(look.get("frame")), Looks.find(look.get("title")));
    }

    Worn with(Look look) {
        return switch (look.kind()) {
            case "name" -> new Worn(look, accent, frame, title);
            case "accent" -> new Worn(name, look, frame, title);
            case "frame" -> new Worn(name, accent, look, title);
            default -> new Worn(name, accent, frame, look);
        };
    }

    public static int scale(Type type, String text, int room, int most) {
        int scale = most;
        while (scale > 1 && type.width(text, false) * scale > room) scale--;
        return scale;
    }

    public int name(Paint p, String text, int x, int y, int room, int scale, int plain, double light) {
        int wide = Math.min(room, p.width(text) * scale) - scale, tall = 7 * scale, tint = accent == null ? 0 : alpha(accent.left(), .3 * light);
        p.box(x - 3, y - 2, wide + 6, tall + 3 + scale).cut(1).fill(tint);
        p.box(x - 3, y + tall + scale, wide + 6, 1).across(accent == null ? 0 : alpha(accent.left(), light), accent == null ? 0 : alpha(accent.right(), light));
        p.text(text, x, y, room, alpha(name == null ? plain : name.left(), light), alpha(name == null ? plain : name.right(), light), scale);
        return wide;
    }

    public void middle(Paint p, String text, int wide, int y, int room, int most, Type type) {
        int scale = scale(type, text, room, most), taken = Math.min(room, type.width(text, false) * scale) - scale;
        name(p, text, (wide - taken) / 2, y + (7 * most - 7 * scale) / 2, room, scale, Theme.TEXT, 1);
    }

    public void head(Paint p, Faces faces, String account, int x, int y, int size, double light) {
        Theme t = p.theme;
        int slot = account == null ? -1 : faces.slot(account), away = size > 8 ? 3 : 2, ring = frame == null ? 0 : 1;
        p.box(x, y, size, size).fill(t.lit);
        p.box(x - away, y - away, size + 2 * away, size + 2 * away).cut(away).ring(alpha(t.a, ring * light), alpha(t.b, ring * light));
        if (size > 32) p.box(x - away - 2, y - away - 2, size + 2 * away + 4, size + 2 * away + 4).cut(away + 1).ring(alpha(t.a, ring), alpha(t.b, ring));
        if (slot >= 0) p.face(slot % Faces.COLUMNS * Faces.PIXELS, slot / Faces.COLUMNS * Faces.PIXELS, Faces.PIXELS, x, y, size, alpha(Theme.WHITE, light));
    }
}
