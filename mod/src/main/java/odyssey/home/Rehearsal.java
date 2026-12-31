package odyssey.home;

import java.util.List;
import java.util.function.Supplier;
import odyssey.ui.Host;
import odyssey.ui.Theme;
import odyssey.ui.Type;
import odyssey.ui.Ui;

public final class Rehearsal implements Host {
    private static final int FRAMES = 40, WIDE = 960, TALL = 540;
    private static final Type LETTERS = new Type() {
        @Override
        public int width(String text, boolean bold) { return text.length() * 6; }

        @Override
        public boolean shape(String text, boolean bold, Glyphs out) {
            for (int i = 0; i < text.length(); i++) out.glyph(i * 6, 0, i * 6 + 5, 8, i, 0, i + 5, 8, 0, false);
            return true;
        }
    };

    private Rehearsal() {}

    public static void of(int main, int accent, List<Supplier<Ui.View>> views) {
        Thread.ofPlatform().daemon().name("rehearsal").priority(Thread.MIN_PRIORITY).start(() -> {
            Ui ui = new Ui(new Rehearsal(), new Theme(main, accent, false));
            float now = 0;
            for (Supplier<Ui.View> view : views) {
                ui.open(view.get(), now);
                for (int i = 0; i < FRAMES; i++) {
                    ui.point(WIDE / 2 + i * 8, 200 + i % 5 * 32);
                    ui.frame(now += .05f, WIDE, TALL, 2, false, false);
                }
            }
        });
    }

    @Override
    public Type type() { return LETTERS; }

    @Override
    public String clipboard() { return ""; }

    @Override
    public void clipboard(String text) {}

    @Override
    public void close() {}
}
