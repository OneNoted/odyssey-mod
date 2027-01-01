package odyssey;

import odyssey.preview.Screens;
import odyssey.preview.Wider;
import org.junit.jupiter.api.Test;

final class OtherWideFontTest extends Looked {
    @Test
    void nothingOverlapsInAWiderFontInTheOtherWindows() { check(Screens.look(new Wider(Screen.letters()), ", wide font", OTHERS)); }
}
