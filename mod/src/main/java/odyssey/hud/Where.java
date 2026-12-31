package odyssey.hud;

import odyssey.settings.Settings;
import odyssey.ui.Icon;
import odyssey.ui.Paint;
import odyssey.ui.Theme;
import odyssey.ui.Type;

final class Where extends Element {
    private String land = "";
    private int x, y, z, name;
    private boolean numbers;

    Where() { super(3, "Location", Icon.PIN, Settings.HUD_COORDINATES); }

    @Override
    protected boolean look(Around now) {
        Lands.Land here = Lands.now().at(now.x, now.z);
        String name = here == null ? "" : here.name();
        int nx = (int) Math.floor(now.x), ny = (int) Math.floor(now.y), nz = (int) Math.floor(now.z);
        boolean on = Settings.HUD_COORDINATES.get(), moved = on && (nx != x || ny != y || nz != z);
        if (!moved && on == numbers && name.equals(land)) return false;
        land = name;
        numbers = on;
        x = nx;
        y = ny;
        z = nz;
        return true;
    }

    private String numbers() { return "x " + x + "  y " + y + "  z " + z; }

    @Override
    protected boolean empty() { return land.isEmpty() && !numbers; }

    @Override
    protected void measure(Type type) {
        name = land.isEmpty() ? 0 : type.width(land, false);
        int inside = Math.max(name, numbers ? type.width(numbers(), false) : 0);
        wide = inside - 1 + 2 * PAD;
        tall = 2 * PAD + (land.isEmpty() || !numbers ? 7 : 18);
    }

    @Override
    protected void paint(Paint p) {
        back(p);
        if (!land.isEmpty()) text(p, land, left(name - 1), PAD, wide, Theme.WHITE);
        p.part(1);
        if (numbers) text(p, numbers(), left(p.width(numbers()) - 1), tall - PAD - 7, wide, p.theme.soft);
    }
}
