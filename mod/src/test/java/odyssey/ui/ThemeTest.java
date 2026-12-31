package odyssey.ui;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

final class ThemeTest {
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void everyIconAndTextStandsOutOnEverySurface(boolean contrast) {
        for (int main : new int[] {0xFF4F7DF3, 0xFF2EB872, 0xFFE0483E, 0xFF9A9A9A}) {
            Theme t = new Theme(main, 0xFFC4D7FF, contrast);
            for (int under : new int[] {t.ink, t.night, t.dusk, t.panelled, t.touched, t.picked, t.key}) {
                for (Hue hue : Hue.values()) clear(t.icon(hue), under, 3, hue + " icon");
                for (int color : under == t.key && !contrast ? new int[] {t.soft, Theme.TEXT} : new int[] {t.soft, t.quiet, Theme.TEXT}) clear(color, under, 4.5, "text");
            }
        }
    }

    private static void clear(int color, int under, double least, String what) {
        double got = Color.contrast(color, under);
        assertTrue(got >= least, what + " only has a contrast of " + got);
    }
}
