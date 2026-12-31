package odyssey.game;

import odyssey.platform.Canvas;
import odyssey.ui.Icon;
import odyssey.ui.Paint;
import odyssey.ui.Quads;
import odyssey.ui.Ui;

final class Plain {
    private Plain() {}

    static void draw(Canvas canvas, Ui ui, int width, int height, int dot) {
        Quads q = ui.quads;
        for (int i = 0; i < q.count(); i++) {
            int own = q.unit(i, dot), kind = q.flags(i) & 7, shift = Math.round(ui.scrolled() * q.factor(i)), x = q.left(i), y = q.top(i) + shift, w = q.width(i), h = q.height(i), color = q.color(i, 0);
            if (!q.visible(i) || (q.flags(i) & 1 << 28) != 0 || kind == Quads.SOFT || kind == Quads.GLYPH || kind == Quads.TILE) continue;
            if (kind == Quads.BACK) fill(canvas, q, i, Math.max(0, x), Math.max(0, y), Math.min(width, x + w), Math.min(height, y + h), 0xC0000000 | color & 0xFFFFFF);
            else if (kind == Quads.ICON) {
                if (q.outlined(i)) icon(canvas, q, i, x, y, own, own, color & 0xFF000000);
                icon(canvas, q, i, x, y, own, 0, color);
            } else {
                int ring = q.color(i, 2);
                fill(canvas, q, i, x, y, x + w, y + h, color);
                fill(canvas, q, i, x, y, x + w, y + dot, ring);
                fill(canvas, q, i, x, y + h - dot, x + w, y + h, ring);
                fill(canvas, q, i, x, y + dot, x + dot, y + h - dot, ring);
                fill(canvas, q, i, x + w - dot, y + dot, x + w, y + h - dot, ring);
            }
        }
    }

    private static void icon(Canvas canvas, Quads q, int i, int x, int y, int own, int around, int color) {
        for (int cell = 0; cell < 81; cell++) if (Icon.dot(q.color(i, 1), q.color(i, 2), q.color(i, 3), cell % 9, cell / 9))
            fill(canvas, q, i, x + cell % 9 * own - around, y + cell / 9 * own - around, x + (cell % 9 + 1) * own + around, y + (cell / 9 + 1) * own + around, color);
    }

    static void labels(Canvas canvas, Ui ui) {
        for (Paint.Label l : ui.labels()) {
            canvas.clip(l.clip0() & 0xFFFF, l.clip0() >>> 16, l.clip1() & 0xFFFF, l.clip1() >>> 16);
            int y = l.y() + Math.round(ui.scrolled() * l.factor());
            for (int i = 0; i < 9 && l.outline() > 0; i++) canvas.text(GameType.component(l.text(), l.bold()), l.x() + (i % 3 - 1) * l.outline(), y + (i / 3 - 1) * l.outline(), l.scale(), l.color() & 0xFF000000);
            canvas.text(GameType.component(l.text(), l.bold()), l.x(), y, l.scale(), l.color());
            canvas.unclip();
        }
    }

    private static void fill(Canvas canvas, Quads q, int i, int x0, int y0, int x1, int y1, int color) {
        x0 = Math.max(x0, q.clip(i, 0));
        y0 = Math.max(y0, q.clip(i, 1));
        x1 = Math.min(x1, q.clip(i, 2));
        y1 = Math.min(y1, q.clip(i, 3));
        if (x1 > x0 && y1 > y0 && color >>> 24 > 0) canvas.fill(x0, y0, x1, y1, color);
    }
}
