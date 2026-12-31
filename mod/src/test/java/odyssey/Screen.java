package odyssey;

import java.io.IOException;
import odyssey.preview.Gl;
import odyssey.preview.Letters;

public final class Screen {
    static final int MAIN = 0xFF4F7DF3, ACCENT = 0xFFC4D7FF;
    private static Letters letters;
    private static Gl gl;

    private Screen() {}

    public static synchronized Letters letters() {
        try {
            return letters == null ? letters = Letters.own() : letters;
        } catch (IOException missing) {
            throw new java.io.UncheckedIOException(missing);
        }
    }

    public static synchronized Gl gl() throws IOException { return gl == null ? gl = new Gl(letters().pages) : gl; }
}
