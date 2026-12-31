package odyssey.hud;

public record Frame(int w, int h, int dot) {
    static final int MARGIN = 8, GAP = 4;

    int down(int pixels) { return Math.floorDiv(pixels, dot) * dot; }
    int up(int pixels) { return -down(-pixels); }
    int near(int pixels) { return down(pixels + dot / 2); }
    int margin() { return MARGIN * dot; }
    int gap() { return GAP * dot; }
    int unit(int percent) { return Math.clamp(Math.round(dot * percent / 100f), smallest(), dot * 2); }
    int smallest() { return (dot + 1) / 2; }
    int percent(int unit) { return Math.round(100f * unit / dot); }
}
