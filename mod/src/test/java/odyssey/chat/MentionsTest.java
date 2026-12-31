package odyssey.chat;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import odyssey.net.Model;
import odyssey.net.Wire;
import org.junit.jupiter.api.Test;

class MentionsTest {
    private final Model.Role blue = new Model.Role("Navigator", List.of(0x5865f2));
    private final Model.Role gold = new Model.Role("Guild Warden", List.of(0xf0b232, 0xe7d983));
    private final Model.Snapshot people = new Model.Snapshot(new Model.Access("member", "1", null, true, null, null, null),
        Map.of("1", new Model.Person("1", "Brannoc", null, gold, null, null, false),
               "2", new Model.Person("2", "Wren", null, blue, null, null, false)), null, 0);

    private List<Pings.Mention> mentions(String text, boolean ping) {
        return Pings.mentions(text, people, new Wire.Chat(2, "b", "discord", "2", null, null, null,
            text, "now", null, ping, null, null, null, null));
    }

    @Test void onlyMyPingIsUnderlinedAndMentionsUseTheSameStopsAsNames() {
        String text = "@Wren, @Guild Warden!";
        var tags = mentions(text, true);
        assertEquals(2, tags.size());
        assertEquals(new Pings.Mention(0, 5, Lines.nameColors(blue), false), tags.getFirst());
        assertEquals(new Pings.Mention(7, 20, Lines.nameColors(gold), true), tags.getLast());
        assertFalse(mentions("@Brannoc", false).getFirst().mine());
        assertTrue(mentions("@navigator @brannoc", true).getLast().mine());
        assertTrue(mentions("Pip@Wren.com @Wren2 @Navigator_2 @Unknown", false).isEmpty());
    }
}
