package odyssey.hud;

import static odyssey.ui.Color.alpha;
import static odyssey.ui.Color.mix;

import java.util.ArrayList;
import java.util.List;
import odyssey.map.Pins;
import odyssey.settings.Settings;
import odyssey.ui.Icon;
import odyssey.ui.Motion;
import odyssey.ui.Paint;
import odyssey.ui.Theme;
import odyssey.ui.Thing;
import odyssey.ui.Type;

final class Compass extends Element {
    private record Mark(Pins.Pin pin, int turn, String far) {}

    private static final int WIDE = 181, MIDDLE = 90, SEEN = 80, FAR = 0xFF6C7486;
    private static final String[] WINDS = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
    private List<Mark> marks = List.of();
    private int heading;

    Compass() { super(1, "Compass", Icon.COMPASS, Settings.HUD_REACH); }

    private static int reach() {
        return switch (Settings.HUD_REACH.get()) {
            case "5 km" -> 5000;
            case "1 km" -> 1000;
            default -> Integer.MAX_VALUE;
        };
    }

    @Override
    protected boolean look(Around now) {
        List<Pins.Pin> pins = Pins.all();
        if (pins.isEmpty() && marks.isEmpty()) return false;
        List<Mark> next = new ArrayList<>(pins.size());
        int most = reach();
        for (Pins.Pin pin : pins) {
            double away = now.away(pin.x() + .5, pin.z() + .5);
            if (away <= most) next.add(new Mark(pin, Math.round(now.turn(pin.x() + .5, pin.z() + .5)), Around.far(away)));
        }
        int faces = Math.round(now.heading());
        if (faces == heading && next.equals(marks)) return false;
        heading = faces;
        marks = next;
        return true;
    }

    @Override
    protected boolean empty() { return marks.isEmpty(); }

    @Override
    protected void measure(Type type) {
        wide = WIDE;
        tall = 33;
    }

    @Override
    protected int pace() { return Motion.GLIDE; }

    private static int faded(int color, int x) {
        double away = Math.abs(x - MIDDLE) / (double) (SEEN + 8);
        return mix(color, FAR, away * away);
    }

    @Override
    protected void paint(Paint p) {
        Theme t = p.theme;
        double dark = dark(p);
        if (dark == 1) back(p);
        else if (dark > .5) {
            int middle = alpha(BLACK, dark), end = alpha(BLACK, 0);
            p.box(0, 0, MIDDLE, tall).across(end, middle);
            p.box(MIDDLE, 0, WIDE - MIDDLE, tall).across(middle, end);
        }
        for (int i = 0; i < 24; i++) {
            int x = MIDDLE + (int) Around.wrap(i * 15 - heading);
            if (Math.abs(x - MIDDLE) > SEEN) continue;
            p.part(i);
            if (i % 3 == 0) text(p, WINDS[i / 3], x - (p.width(WINDS[i / 3]) - 1) / 2, 3, 20, t.contrast ? Theme.WHITE : faded(i % 6 == 0 ? Theme.WHITE : t.soft, x));
            else {
                p.box(x + 1, 5, 1, 3).fill(BLACK);
                p.box(x, 5, 1, 3).fill(Theme.WHITE);
            }
        }
        Mark front = marks.getFirst();
        for (Mark mark : marks) if (Math.abs(mark.turn) < Math.abs(front.turn)) front = mark;
        for (Mark mark : marks) {
            p.part(mark.pin.toString());
            Thing thing = Math.abs(mark.turn) <= SEEN ? Thing.PIN : Thing.arrow(mark.turn < 0 ? 6 : 2);
            p.outlined(() -> p.thing(thing, MIDDLE + Math.clamp(mark.turn, -SEEN, SEEN) - thing.wide / 2, 12));
        }
        int far = p.width(front.far), room = WIDE - 20 - far - 5, name = Math.min(room, p.width(front.pin.name())), left = (WIDE - name - 5 - far + 1) / 2;
        p.part(51);
        text(p, front.pin.name(), left, 24, room, t.soft);
        p.part(52);
        text(p, front.far, left + name + 5, 24, far, Theme.WHITE);
    }
}
