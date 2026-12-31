package odyssey.sidebar;

import java.util.List;

public record Box(int x, int y, int w, int h) {
    public int right() { return x + w; }
    public int bottom() { return y + h; }
    boolean meets(Box other) { return x < other.right() && other.x < right() && y < other.bottom() && other.y < bottom(); }

    static Box largest(Box area, List<Box> taken, int wide, int tall) {
        Box best = null;
        List<Box> near = taken.stream().filter(area::meets).toList();
        int n = near.size();
        for (int l = -1; l < n; l++) for (int r = -1; r < n; r++) {
            int left = l < 0 ? area.x : Math.max(area.x, near.get(l).right()), right = r < 0 ? area.right() : Math.min(area.right(), near.get(r).x);
            if (right - left < wide) continue;
            for (int t = -1; t < n; t++) for (int b = -1; b < n; b++) {
                int top = t < 0 ? area.y : Math.max(area.y, near.get(t).bottom()), bottom = b < 0 ? area.bottom() : Math.min(area.bottom(), near.get(b).y);
                Box one = new Box(left, top, right - left, bottom - top);
                if (one.h >= tall && (best == null || one.w * one.h > best.w * best.h) && near.stream().noneMatch(one::meets)) best = one;
            }
        }
        return best;
    }
}
