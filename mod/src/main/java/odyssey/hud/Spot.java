package odyssey.hud;

public record Spot(int across, boolean up, int x, int y, int dot, boolean shown) {
    static Spot of(Place place, int wide, int high, int dot, int tall) {
        Frame f = new Frame(wide, high, dot);
        int x = place.x() * dot, y = place.y() * dot;
        return new Spot(place.across(), place.down() == 2, place.across() == 0 ? x : place.across() == 1 ? wide / 2 + x : wide - x,
            place.down() == 0 ? y : place.down() == 2 ? high - y : place.box(f, 1, tall).y(), f.unit(place.percent()), place.shown());
    }

    public Box holds(Box room) {
        int w = room.w() * dot, h = room.h() * dot;
        return new Box(x - w * across / 2, up ? y - h : y, w, h);
    }
}
