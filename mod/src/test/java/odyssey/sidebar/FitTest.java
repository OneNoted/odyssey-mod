package odyssey.sidebar;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

final class FitTest {
    @Test
    void aLongTooltipIsWholeWhereverThePointerIs() {
        for (int high : new int[] {240, 270, 360, 720}) for (int h : new int[] {8, 60, 200, 235, 262, 300, 420, 700}) for (int y = 0; y < high; y += 7) for (int x = 200; x < 427; x += 13) {
            Fit fit = Fit.of(427, high, x, y, 170, h);
            float left = fit.x() * fit.scale(), top = fit.y() * fit.scale(), right = left + 170 * fit.scale(), low = top + h * fit.scale();
            String where = fit + " for " + h + " of " + high + " at " + x + "," + y;
            assertTrue(top >= 2 && low <= high - 2, where);
            assertTrue(left >= 3 && right <= 428, where);
            assertTrue(right <= x || left >= x, "it leaves the item free: " + where);
        }
    }

    @Test
    void onlyWhatIsTooLongGetsSmaller() {
        assertEquals(new Fit(1, 112, 88), Fit.of(427, 240, 100, 100, 170, 60), "where the game puts it");
        assertEquals(1, Fit.of(427, 240, 100, 100, 170, 230).scale());
        assertEquals(240 / 310f, Fit.of(427, 240, 100, 100, 170, 300).scale(), .01, "about as Wynntils does it");
    }
}
