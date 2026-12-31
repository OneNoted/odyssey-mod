package odyssey;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.sun.management.ThreadMXBean;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.management.ManagementFactory;
import java.util.List;
import java.util.function.Function;
import java.util.function.IntConsumer;
import odyssey.preview.Gl;
import odyssey.preview.Letters;
import odyssey.preview.Preview.Stage;
import odyssey.ui.Node;
import odyssey.ui.Paint;
import odyssey.ui.Ui;

public final class Screen {
    public static final int MAIN = 0xFF4F7DF3, ACCENT = 0xFFC4D7FF;
    private static Letters letters;
    private static Gl gl;

    private Screen() {}

    public static synchronized Letters letters() {
        try {
            return letters == null ? letters = Letters.own() : letters;
        } catch (IOException missing) {
            throw new UncheckedIOException(missing);
        }
    }

    public static synchronized Gl gl() throws IOException { return gl == null ? gl = new Gl(letters().pages) : gl; }

    public static Stage stage(int dot, boolean still) { return stage(dot, still, 480, 270); }
    public static Stage stage(int dot, boolean still, int wide, int high) { return new Stage(letters(), dot, MAIN, ACCENT, still, wide, high); }

    public static Ui.View view(Function<Ui, Node> build) {
        return new Ui.View() {
            @Override
            public String title() { return "Test"; }

            @Override
            public Node build(Ui ui) { return build.apply(ui); }
        };
    }

    public static List<Paint.Label> labels(Stage stage, float now) {
        stage.ui.invalidate();
        stage.ui.frame(now, stage.ui.width(), stage.ui.height(), stage.ui.dot(), true, true);
        return stage.ui.labels();
    }

    public static String told(Stage stage, float now) { return String.join("|", labels(stage, now).stream().map(Paint.Label::text).toList()); }

    static void allocatesNothing(IntConsumer frame) {
        ThreadMXBean threads = (ThreadMXBean) ManagementFactory.getThreadMXBean();
        for (int i = 0; i < 20_000; i++) frame.accept(i);
        long before = threads.getCurrentThreadAllocatedBytes();
        for (int i = 20_000; i < 30_000; i++) frame.accept(i);
        assertEquals(0, (threads.getCurrentThreadAllocatedBytes() - before) / 10_000);
    }
}
