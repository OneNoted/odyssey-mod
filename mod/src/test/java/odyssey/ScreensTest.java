package odyssey;

import odyssey.preview.Screens;
import org.junit.jupiter.api.Test;

final class ScreensTest extends Looked {
    @Test
    void nothingOverlapsSticksOutOrHidesFromTheKeyboard() { check(Screens.look(Screen.letters(), "", SOME)); }

    @Test
    void everythingCanBeReadInEveryThemeAndLook() { check(Screens.read(Screen.letters())); }
}
