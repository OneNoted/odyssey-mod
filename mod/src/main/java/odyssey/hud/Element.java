package odyssey.hud;


import java.util.List;
import odyssey.settings.Setting;
import odyssey.settings.Settings;
import odyssey.ui.Icon;
import odyssey.ui.Kit;
import odyssey.ui.Motion;
import odyssey.ui.Paint;
import odyssey.ui.Type;

public abstract class Element {
    protected static final int PAD = 5;
    public final int code;
    public final String name;
    public final Icon icon;
    final List<Setting<?>> settings;
    protected int wide, tall, side;

    protected Element(int code, String name, Icon icon, Setting<?>... settings) {
        this.code = code;
        this.name = name;
        this.icon = icon;
        this.settings = List.of(settings);
    }

    protected abstract boolean look(Around now);
    protected abstract boolean empty();
    protected abstract void measure(Type type);
    protected abstract void paint(Paint p);
    protected boolean waits() { return false; }
    protected boolean helps() { return false; }
    protected int pace() { return Motion.NONE; }

    final void size(Type type, int side) {
        this.side = side;
        if (empty() && !waits()) {
            wide = type.width(name, false) - 1 + 2 * PAD;
            tall = 7 + 2 * PAD;
        } else measure(type);
    }

    final void draw(Paint p) {
        if (!empty() || waits()) {
            paint(p);
            return;
        }
        back(p);
        text(p, name, left(p.width(name) - 1), (tall - 7) / 2, wide, p.theme.soft);
    }

    protected final int left(int width) { return side == 0 ? PAD : side == 1 ? (wide - width) / 2 : wide - PAD - width; }

    protected final void back(Paint p) {
        double dark = p.theme.contrast ? 1 : switch (Settings.HUD_BACK.get()) {
            case "Light" -> .75;
            case "Dark" -> .9;
            default -> 0;
        };
        if (dark > 0) Kit.veil(p, 0, 0, wide, tall, dark);
    }

    protected static int text(Paint p, String text, int x, int y, int room, int color) {
        int[] width = new int[1];
        p.outlined(() -> width[0] = p.text(text, x, y, room, color));
        return width[0];
    }

    protected static void mark(Paint p, Icon icon, int x, int y, int color) {
        p.outlined(() -> p.mark(icon, x, y, color));
    }
}
