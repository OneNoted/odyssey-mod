package odyssey.preview;

import odyssey.ui.Type;

public record Wider(Type type) implements Type {
    private static final float MORE = 1.3f;

    @Override
    public int width(String text, boolean bold) { return (int) Math.ceil(type.width(text, bold) * MORE); }

    @Override
    public boolean shape(String text, boolean bold, Glyphs out) {
        return type.shape(text, bold, (x0, y0, x1, y1, u0, v0, u1, v1, page, gray) -> out.glyph(x0 * MORE, y0, x1 * MORE, y1, u0, v0, u1, v1, page, gray));
    }
}
