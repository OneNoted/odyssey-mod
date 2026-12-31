package odyssey.ui;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import odyssey.chat.Lines;
import odyssey.net.Model;
import org.junit.jupiter.api.Test;

class ChatColorTest {
    @Test void roleNamesKeepTheirHueOnSnowGrassAndAtNight() {
        var role = new Model.Role("Navigator", List.of(0x5865f2, 0x992d22, 0x1f8b4c, 0, 0xffffff, 0x55fffe));
        var colors = Lines.nameColors(role);
        assertEquals(0x5865f2, role.colors().getFirst());
        assertEquals(List.of(0x8791ff, 0xff6c5d, 0x00b34b), colors.subList(0, 3));
        assertEquals(0xffffff, colors.get(4));
        assertEquals(0x55fffe, colors.get(5));
        for (int color : colors) {
            assertTrue(Color.contrast(color, 0x777d7c) >= 1.5);
            assertTrue(Color.contrast(color, 0x1e310e) >= 5);
            assertTrue(Color.contrast(color, 0x080d06) >= 7);
            assertNotEquals(5636095, color);
        }
    }
}
