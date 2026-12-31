package odyssey.sidebar;

public record Fit(float scale, int x, int y) {
    private static final int BESIDE = 12, ROOM = 10, BELOW = 3, EDGE = 5, LEAST = 4;

    public static Fit of(int wide, int high, int pointerX, int pointerY, int w, int h) {
        float scale = Math.min(1, (high - ROOM) / (float) h);
        int across = (int) Math.ceil(w * scale), tall = (int) Math.ceil(h * scale), low = high - tall - BELOW, left = pointerX + BESIDE;
        if (left + across > wide) left = Math.max(pointerX - BESIDE - across, LEAST);
        int top = Math.max(Math.min(pointerY - BESIDE, low), Math.min(EDGE, low));
        return new Fit(scale, Math.round(left / scale), Math.round(top / scale));
    }
}
