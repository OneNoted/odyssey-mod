package odyssey.chat;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class NameShadesTest {
    @Test void visibleNamesKeepTheirAnimationAcrossRepeatedGuildLayouts() {
        record Ink(int rgb) {}
        var shades = new NameShades();
        var original = new Lines.Shade(List.of(0x443322, 0x996633), 0);
        var visible = new Ink(original.rgb(0));
        shades.put(visible, original);
        var other = new Lines.Shade(List.of(visible.rgb(), 0xffffff), 0);
        for (int i = 0; i < 16_384; i++) {
            var glyph = new Ink(visible.rgb());
            shades.put(glyph, other);
            assertSame(other, shades.get(glyph));
        }
        assertNull(shades.get(new Ink(visible.rgb())));
        assertSame(original, shades.get(visible));
        shades.clear();
        assertNull(shades.get(visible));
    }
}
