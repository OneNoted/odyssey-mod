package odyssey.map;

import java.util.HashMap;
import java.util.Map;
import odyssey.ui.Type;

final class Words implements Type {
    private record Word(int width, float[] places, int[] marks) {}

    private int pair = -1;
    private final Map<String, Word> words = new HashMap<>();

    int pair() { return Math.max(0, pair); }
    void clear() {
        words.clear();
        pair = -1;
    }
    boolean knows(String text) { return words.containsKey(text); }

    void learn(Type type, String text) {
        float[] places = new float[text.length() * 4];
        int[] marks = new int[text.length() * 3];
        int[] count = {0, pair};
        boolean whole = type.shape(text, false, (x0, y0, x1, y1, u0, v0, u1, v1, page, gray) -> {
            if (count[1] < 0) count[1] = page >> 1;
            int i = count[0]++;
            if (i >= text.length()) return;
            places[i * 4] = x0;
            places[i * 4 + 1] = y0;
            places[i * 4 + 2] = x1;
            places[i * 4 + 3] = y1;
            marks[i * 3] = u0 | v0 << 16;
            marks[i * 3 + 1] = u1 | v1 << 16;
            marks[i * 3 + 2] = page << 1 | (gray ? 1 : 0);
        });
        pair = count[1];
        int kept = whole ? Math.min(count[0], text.length()) : 0;
        words.put(text, new Word(type.width(text, false), java.util.Arrays.copyOf(places, kept * 4), java.util.Arrays.copyOf(marks, kept * 3)));
    }

    @Override
    public int width(String text, boolean bold) { return words.get(text).width; }

    @Override
    public boolean shape(String text, boolean bold, Glyphs out) {
        Word word = words.get(text);
        for (int i = 0; i < word.places.length / 4; i++) {
            int from = word.marks[i * 3], to = word.marks[i * 3 + 1], page = word.marks[i * 3 + 2];
            out.glyph(word.places[i * 4], word.places[i * 4 + 1], word.places[i * 4 + 2], word.places[i * 4 + 3], from & 0xFFFF, from >>> 16, to & 0xFFFF, to >>> 16, page >> 1, (page & 1) != 0);
        }
        return true;
    }
}
