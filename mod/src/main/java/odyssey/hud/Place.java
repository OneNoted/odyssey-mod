package odyssey.hud;

public record Place(int across, int down, int x, int y, int percent, boolean shown) {
    private static final String[] SIDES = {"left of", "left", "right", "right of"}, ENDS = {"above", "top", "bottom", "below"};

    public Place {
        if (across < 0 || across > 2 || down < 0 || down > 2 || percent < 10 || percent > 250) throw new IllegalArgumentException("No such place");
    }

    static Place of(Box box, Frame f, int percent) {
        int across = nearest(box.x(), box.w(), f.w()), down = nearest(box.y(), box.h(), f.h());
        return new Place(across, down, offset(across, box.x(), box.w(), f.w(), f), offset(down, box.y(), box.h(), f.h(), f), percent, true);
    }

    private static int nearest(int at, int size, int room) {
        int far = room - at - size, middle = Math.abs(at - (room - size) / 2);
        return middle < Math.min(at, far) ? 1 : at <= far ? 0 : 2;
    }

    private static int offset(int side, int at, int size, int room, Frame f) {
        return Math.round((side == 0 ? at : side == 1 ? at - f.down((room - size) / 2) : f.down(room - size) - at) / (float) f.dot());
    }

    private static int at(int side, int offset, int size, int room, Frame f) { return side == 0 ? offset * f.dot() : side == 1 ? f.down((room - size) / 2) + offset * f.dot() : f.down(room - size) - offset * f.dot(); }

    Box box(Frame f, int wide, int tall) {
        int unit = f.unit(percent), w = wide * unit, h = tall * unit;
        return new Box(at(across, x, w, f.w(), f), at(down, y, h, f.h(), f), w, h).within(f);
    }

    Place shown(boolean on) { return new Place(across, down, x, y, percent, on); }
    Place sized(int percent) { return new Place(across, down, x, y, percent, shown); }

    String says() { return part(SIDES, x, across, " dots", " the ") + ", " + part(ENDS, y, down, " dots", " the ") + ", size " + percent + "%"; }

    String brief() { return part(SIDES, x, across, "", " ") + ", " + part(ENDS, y, down, "", " ") + ", " + percent + "%"; }

    private static String part(String[] words, int dots, int anchor, String unit, String the) {
        if (anchor == 1 && dots == 0) return "centred";
        String many = Math.abs(dots) == 1 && !unit.isEmpty() ? " dot" : unit;
        return Math.abs(dots) + many + (anchor == 1 ? " " + words[dots < 0 ? 0 : 3] + the + "middle" : " from" + the + words[anchor == 0 ? 1 : 2]);
    }
}
