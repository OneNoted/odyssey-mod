package odyssey.ui;

public interface Type {
    int width(String text, boolean bold);

    boolean shape(String text, boolean bold, Glyphs out);

    interface Glyphs {
        void glyph(float x0, float y0, float x1, float y1, int u0, int v0, int u1, int v1, int page, boolean gray);
    }
}
