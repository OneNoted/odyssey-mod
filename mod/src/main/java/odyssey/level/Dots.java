package odyssey.level;

import java.util.Arrays;
import java.util.function.IntBinaryOperator;
import odyssey.ui.Art;

public final class Dots {
    private int[] all = new int[1024];
    private int size, left = Integer.MAX_VALUE, top = Integer.MAX_VALUE, right = Integer.MIN_VALUE, bottom = Integer.MIN_VALUE;
    private float seen = 1;

    public Dots clear() {
        size = 0;
        left = top = Integer.MAX_VALUE;
        right = bottom = Integer.MIN_VALUE;
        seen = 1;
        return this;
    }

    Dots seen(float share) {
        seen = share;
        return this;
    }

    public Dots edel(int x, int y, float share) {
        seen(share).art(x, y, 9, 9, 1, Art::edel);
        return seen(1);
    }

    void add(int x, int y, int w, int h, int color) {
        int alpha = Math.round((color >>> 24) * seen);
        if (alpha <= 0 || w <= 0 || h <= 0) return;
        if (size + 5 > all.length) all = Arrays.copyOf(all, all.length * 2);
        all[size++] = x;
        all[size++] = y;
        all[size++] = w;
        all[size++] = h;
        all[size++] = alpha << 24 | color & 0xFFFFFF;
        left = Math.min(left, x);
        top = Math.min(top, y);
        right = Math.max(right, x + w);
        bottom = Math.max(bottom, y + h);
    }

    void art(int x, int y, int wide, int tall, int scale, IntBinaryOperator color) {
        for (int row = 0; row < tall; row++) for (int from = 0, to; from < wide; from = to) {
            int one = color.applyAsInt(from, row);
            for (to = from + 1; to < wide && color.applyAsInt(to, row) == one; ) to++;
            add(x + from * scale, y + row * scale, (to - from) * scale, scale, one);
        }
    }

    public boolean isEmpty() { return size == 0; }
    public int count() { return size / 5; }
    public int get(int rect, int part) { return all[rect * 5 + part]; }
    public int left() { return left; }
    public int top() { return top; }
    public int right() { return right; }
    public int bottom() { return bottom; }
}
