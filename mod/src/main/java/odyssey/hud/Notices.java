package odyssey.hud;

import java.util.function.Consumer;
import odyssey.level.Corner;
import odyssey.level.Dots;
import odyssey.settings.Settings;
import odyssey.ui.Icon;
import odyssey.ui.Paint;
import odyssey.ui.Type;

public final class Notices extends Element {
    static final int CODE = 4;
    private static volatile Consumer<String> listener = name -> {};
    private final Corner.Example example = new Corner.Example();

    Notices() { super(CODE, "Notices", Icon.BELL, Settings.HUD_NOTICES); }

    public static void listen(Consumer<String> finished) { listener = finished; }
    static void finished(String list) { listener.accept(list); }

    @Override
    protected boolean look(Around now) { return false; }

    @Override
    protected boolean waits() { return true; }

    @Override
    protected boolean empty() { return true; }

    @Override
    protected void measure(Type type) {
        wide = example.wide(text -> type.width(text, false));
        tall = Corner.Example.TALL;
    }

    @Override
    protected void paint(Paint p) {
        Dots dots = example.draw(side, wide, p::width, (text, x, y, scale, color, seen) -> p.text(text, x, y, wide, color, color, scale));
        for (int i = 0; i < dots.count(); i++) p.box(dots.get(i, 0), dots.get(i, 1), dots.get(i, 2), dots.get(i, 3)).fill(dots.get(i, 4));
        example.words();
    }
}
