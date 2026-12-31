package odyssey.hud;

public record Box(int x, int y, int w, int h) {
    public int right() { return x + w; }
    public int bottom() { return y + h; }
    int middle(boolean across) { return across ? x + w / 2 : y + h / 2; }
    Box to(int x, int y) { return new Box(x, y, w, h); }
    boolean hits(Box o) { return x < o.right() && o.x < right() && y < o.bottom() && o.y < bottom(); }

    boolean hits(java.util.List<Box> all) {
        for (Box one : all) if (hits(one)) return true;
        return false;
    }

    private boolean holds(Box o) { return x <= o.x && y <= o.y && right() >= o.right() && bottom() >= o.bottom(); }

    public static java.util.List<Box> outer(java.util.List<Box> all) {
        java.util.List<Box> out = new java.util.ArrayList<>();
        for (Box one : new java.util.LinkedHashSet<>(all)) if (all.stream().noneMatch(other -> !other.equals(one) && other.holds(one))) out.add(one);
        return out;
    }

    Box within(Frame f) { return to(Math.max(0, Math.min(x, f.down(f.w() - w))), Math.max(0, Math.min(y, f.down(f.h() - h)))); }
}
