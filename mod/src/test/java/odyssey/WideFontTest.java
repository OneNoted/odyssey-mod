package odyssey;

import odyssey.preview.Screens;
import odyssey.preview.Wider;
import org.junit.jupiter.api.Test;

final class WideFontTest extends Looked {
    @Test
    void nothingOverlapsInAWiderFont() { check(Screens.look(new Wider(Screen.letters()), ", wide font", SOME)); }
}
