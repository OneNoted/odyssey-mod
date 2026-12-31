package odyssey.map;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import odyssey.ui.Type;

final class Words implements Type {
    private record Glyph(float x0, float y0, float x1, float y1, int u0, int v0, int u1, int v1, int page, boolean gray) {}
    private record Word(int width, List<Glyph> glyphs) {}

    private final Map<String, Word> words = new HashMap<>();
    private int pair = -1;

    int pair() { return Math.max(0, pair); }

    void learn(Type type, String text) {
        List<Glyph> glyphs = new ArrayList<>();
        boolean whole = type.shape(text, false, (x0, y0, x1, y1, u0, v0, u1, v1, page, gray) -> glyphs.add(new Glyph(x0, y0, x1, y1, u0, v0, u1, v1, page, gray)));
        if (pair < 0 && !glyphs.isEmpty()) pair = glyphs.getFirst().page >> 1;
        words.put(text, new Word(type.width(text, false), whole ? List.copyOf(glyphs) : List.of()));
    }

    @Override
    public int width(String text, boolean bold) { return words.get(text).width; }

    @Override
    public boolean shape(String text, boolean bold, Glyphs out) {
        for (Glyph one : words.get(text).glyphs) out.glyph(one.x0, one.y0, one.x1, one.y1, one.u0, one.v0, one.u1, one.v1, one.page, one.gray);
        return true;
    }
}
