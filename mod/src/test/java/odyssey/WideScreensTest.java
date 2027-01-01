package odyssey;

import odyssey.preview.Screens;
import odyssey.preview.Wider;
import org.junit.jupiter.api.Test;

final class WideScreensTest {
    @Test
    void nothingOverlapsInAWiderFontEither() { ScreensTest.check(Screens.look(new Wider(Screen.letters()), ", wide font")); }
}
