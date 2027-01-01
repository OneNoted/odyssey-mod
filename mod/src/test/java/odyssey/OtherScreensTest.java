package odyssey;

import odyssey.preview.Screens;
import org.junit.jupiter.api.Test;

final class OtherScreensTest extends Looked {
    @Test
    void nothingOverlapsInTheOtherWindows() { check(Screens.look(Screen.letters(), "", OTHERS)); }
}
