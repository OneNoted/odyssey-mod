package odyssey.chat;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import odyssey.net.Lists;
import odyssey.settings.Settings;
import org.junit.jupiter.api.Test;

class PingsTest {
    @Test void matchesOnlyValidAliasesAndOnlyAtWordBoundaries() {
        var roles = new Lists.Ping[]{ new Lists.Ping("Defense", List.of("de-f", "def", "defend")) };
        assertEquals("@def", Pings.matches(Pings.suffix("/g @DE"), roles).getFirst().replacement());
        assertEquals("", Pings.suffix("mail@de"));
        assertTrue(Pings.matches("@no", roles).isEmpty());
        assertTrue(Pings.matches("@de", null).isEmpty());
    }

    @Test void roleWinsAndQuietHoursWrapAroundMidnight() {
        assertEquals(Pings.Sound.QUIET, Pings.sound("jaybird", "Jay", false, 9));
        assertEquals(Pings.Sound.NAME, Pings.sound("@jay!", "Jay", false, 9));
        assertEquals(Pings.Sound.ROLE, Pings.sound("Jay", "Jay", true, 9));
        Settings.QUIET_HOURS.set(true);
        try {
            for (int hour : List.of(23, 0, 7)) assertEquals(Pings.Sound.QUIET, Pings.sound("Jay", "Jay", true, hour));
            assertEquals(Pings.Sound.ROLE, Pings.sound("Jay", "Jay", true, 8));
        } finally { Settings.QUIET_HOURS.set(false); }
    }
}
