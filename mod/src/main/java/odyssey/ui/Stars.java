package odyssey.ui;

import static odyssey.ui.Color.alpha;

import java.util.BitSet;

final class Stars {
    static final int COLOR = 0xFFC3CCF0, CELL = 21, MOST = 600, AWAY = 6;
    private static final int GRAIN = 4;
    private final BitSet taken = new BitSet();
    private int wide, tall;

    void stars(Paint p, Node window, Node scroller) {
        int left = window.at[0] + Kit.MARGIN, top = window.at[1] + Kit.MARGIN, w = window.size[0] - 2 * Kit.MARGIN, h = window.size[1] - 2 * Kit.MARGIN;
        wide = Math.ceilDiv(left + w, GRAIN) + 1;
        tall = Math.ceilDiv(top + h, GRAIN) + 1;
        taken.clear();
        take(left, top, w, Kit.STRIP);
        if (scroller != null) take(scroller.at[0], scroller.at[1], scroller.size[0], scroller.size[1]);
        Quads q = p.quads;
        for (int i = 0; i < q.count(); i++) if (q.width(i) * 10L < 9L * w * p.dot || q.height(i) * 10L < 9L * h * p.dot) take(q.left(i) / p.dot, q.top(i) / p.dot, Math.ceilDiv(q.width(i), p.dot) + 1, Math.ceilDiv(q.height(i), p.dot) + 1);
        for (Paint.Label label : p.labels) take(label.x() / p.dot, label.y() / p.dot, p.type.width(label.text(), label.bold()) * label.scale() / p.dot + 1, 9 * label.scale() / p.dot + 1);
        int cell = Math.max(CELL, (int) Math.ceil(Math.sqrt((double) w * h / MOST)));
        p.enter(Paint.number("stars"), left, top, w, h);
        for (int down = 0; down < h / cell; down++) for (int across = 0; across < w / cell; across++) {
            long seed = Paint.number(across + "," + down) * 0x9E3779B97F4A7C15L;
            int x = across * cell + (int) (seed >>> 40) % cell, y = down * cell + (int) (seed >>> 20 & 0xFFFFF) % cell;
            double light = Math.pow((seed & 0xFFFF) / 65535.0, 3) * .5;
            if (light > .06 && !taken.get((top + y) / GRAIN * wide + (left + x) / GRAIN)) p.box(x, y, 1, 1).fill(alpha(COLOR, light));
        }
    }

    private void take(int x, int y, int w, int h) {
        int from = Math.clamp((x - AWAY) / GRAIN, 0, wide), to = Math.clamp((x + w + AWAY) / GRAIN + 1, 0, wide), end = Math.clamp((y + h + AWAY) / GRAIN + 1, 0, tall);
        for (int row = Math.clamp((y - AWAY) / GRAIN, 0, tall); row < end && from < to; row++) taken.set(row * wide + from, row * wide + to);
    }
}
