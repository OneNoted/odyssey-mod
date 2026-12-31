package odyssey.hud;

import java.util.ArrayList;
import java.util.List;
import odyssey.ui.Icon;
import odyssey.ui.Paint;
import odyssey.ui.Theme;
import odyssey.ui.Type;

final class NextDoor extends Element {
    private record Way(String name, Icon arrow, String far) {}

    private static final Icon[] ARROWS = {Icon.TO_NORTH, Icon.TO_NORTH_EAST, Icon.TO_EAST, Icon.TO_SOUTH_EAST, Icon.TO_SOUTH, Icon.TO_SOUTH_WEST, Icon.BACK, Icon.TO_NORTH_WEST};
    private static final int ROW = 10, MOST = 8;
    private List<Way> ways = List.of();

    NextDoor() { super(5, "Nearby territories", Icon.LINKED); }

    @Override
    protected boolean look(Around now) {
        Lands lands = Lands.now();
        Lands.Land here = lands.at(now.x, now.z);
        if (here == null && ways.isEmpty()) return false;
        List<Way> next = new ArrayList<>();
        for (int i = 0; here != null && i < here.links().size() && next.size() < MOST; i++) {
            Lands.Land to = lands.named(here.links().get(i));
            if (to == null) continue;
            double x = to.nearX(now.x), z = to.nearZ(now.z);
            next.add(new Way(to.name(), ARROWS[Math.floorMod(Math.round(now.turn(x, z) / 45), 8)], Around.far(now.away(x, z))));
        }
        if (next.equals(ways)) return false;
        ways = next;
        return true;
    }

    @Override
    protected boolean empty() { return ways.isEmpty(); }

    @Override
    protected void measure(Type type) {
        wide = 0;
        for (Way way : ways) wide = Math.max(wide, type.width(way.name, false));
        wide = Math.clamp(wide + 18 + type.width("888.8 km", false) + 2 * PAD, 80, 200);
        tall = ways.size() * ROW - 3 + 2 * PAD;
    }

    @Override
    protected void paint(Paint p) {
        back(p);
        for (int i = 0; i < ways.size(); i++) {
            Way way = ways.get(i);
            int y = PAD + i * ROW, far = p.width(way.far);
            p.part(i);
            mark(p, way.arrow, PAD, y, p.theme.icon(way.arrow.hue));
            text(p, way.name, PAD + 11, y, wide - 2 * PAD - 16 - far, p.theme.soft);
            p.part(i + 20);
            text(p, way.far, wide - PAD - far + 1, y, far, Theme.WHITE);
        }
    }
}
