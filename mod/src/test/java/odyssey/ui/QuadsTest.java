package odyssey.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class QuadsTest {
    private final Quads quads = new Quads();

    private void paint(int pages, boolean chart) {
        quads.begin();
        for (int half = 0; half < 2; half++) {
            for (int page = 0; page < pages; page++) quads.add(half * 100 + page, Quads.GLYPH, 0, 0, 8, 8, 0, -1).glyph(0, 0, page * 2, false, 0);
            if (half == 0 && chart) quads.add(99, Quads.CHART, 0, 0, 8, 8, 0, -1);
        }
        quads.finish(0, true, false, false);
    }

    @Test
    void nothingToDrawIsNotTooMuchToDraw() {
        paint(0, false);
        assertEquals(0, quads.count());
        assertEquals(0, quads.layers());
        assertFalse(quads.crowded());
    }

    @Test
    void textOnMorePagesThanFitIsTooMuchUntilThereIsLess() {
        paint(7, false);
        assertFalse(quads.crowded(), "sorted by page it still fits");
        assertEquals(7, quads.layers());
        paint(5, true);
        assertTrue(quads.crowded());
        assertEquals(0, quads.layers());
        paint(0, false);
        assertFalse(quads.crowded());
        paint(2, true);
        assertFalse(quads.crowded());
        assertTrue(quads.layers() > 0);
    }
}
