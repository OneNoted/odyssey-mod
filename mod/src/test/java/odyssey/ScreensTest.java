package odyssey;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import odyssey.preview.Screens;
import odyssey.preview.Wider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

final class ScreensTest {
    private static final Set<String> KNOWN = Set.of();

    @AfterEach
    void forget() { odyssey.lookup.Results.typed(""); }

    @Test
    void nothingOverlapsSticksOutOrHidesFromTheKeyboard() { check(Screens.look(Screen.letters(), "")); }

    @Test
    void norInAWiderFont() { check(Screens.look(new Wider(Screen.letters()), ", wide font")); }

    @Test
    void everythingCanBeReadInEveryThemeAndLook() { check(Screens.read(Screen.letters())); }

    @AfterEach
    void nothingStaysOpen() throws InterruptedException { Screens.held().forEach((kind, count) -> assertTrue(count <= 1, count + " of " + kind + " are still held")); }

    private static void check(Map<String, ? extends Set<String>> found) {
        List<String> left = found.entrySet().stream().filter(one -> KNOWN.stream().noneMatch(one.getKey()::startsWith)).map(one -> one.getKey() + " (" + String.join(" | ", one.getValue()) + ")").toList();
        assertEquals("", String.join("\n", left));
    }
}
