package odyssey;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import odyssey.preview.Screens;
import org.junit.jupiter.api.AfterEach;

abstract class Looked {
    static final List<Screens.Size> SOME = Screens.SIZES.stream().filter(Looked::first).toList(), OTHERS = Screens.SIZES.stream().filter(size -> !first(size)).toList();

    private static boolean first(Screens.Size size) { return size.width() < 1000 || size.scale() == 4; }

    @AfterEach
    void forget() { odyssey.lookup.Results.typed(""); }

    @AfterEach
    void nothingStaysOpen() throws InterruptedException { Screens.held().forEach((kind, count) -> assertTrue(count <= 1, count + " of " + kind + " are still held")); }

    static void check(Map<String, ? extends Set<String>> found) {
        assertEquals("", String.join("\n", found.entrySet().stream().map(one -> one.getKey() + " (" + String.join(" | ", one.getValue()) + ")").toList()));
    }
}
