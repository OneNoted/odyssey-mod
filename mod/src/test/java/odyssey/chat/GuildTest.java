package odyssey.chat;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import odyssey.chat.Guild.Part;
import org.junit.jupiter.api.Test;

class GuildTest {
    private static Part part(String text, int color, Part... children) { return new Part(text, color, null, null, List.of(children)); }

    @Test void onlyStructuredGuildLinesAndConsistentNicknameHoversCount() {
        var space = part(" ", -1);
        var parts = List.of(part("\ue000", -1), space, part("\ue001", -1, part("\ue002", 0)), space,
            part("Wren:", 0x00aaaa), part(" hi", -1, part("\n\ue004 there", -1)));
        assertEquals(new Guild("Wren", "Wren", "hi there"), Guild.parse(new Part("", 5636095, null, null, parts)));
        assertNull(Guild.parse(new Part("", 1, null, null, parts)));
        assertNull(Guild.parse(new Part("", 5636095, null, null, parts.subList(1, 6))));
        assertEquals("Wren", Guild.real("Jay", "Jay's real username is Wren"));
        assertNull(Guild.real("Jay", "Jay's real name is Wren\nJay's real name is Pip"));
        assertNull(Guild.real("Jay", "Bob's real name is Wren"));
    }

    @Test void wrapsPreserveLinksAndRejectUnmarkedBodies() {
        assertEquals("https://example.test/123456789012345", Guild.unwrap(" https://example.test/12345\n\ue004 6789012345"));
        for (String invalid : List.of(" bad\nnew", "nospace", " \t", " §b", " " + "x".repeat(401))) assertNull(Guild.unwrap(invalid));
        assertEquals(0x55fffe, Lines.safe(5636095));
        assertEquals("ok", Lines.clean("\ue004ok"));
    }

    @Test void theHeadOfAGuildLineIsFoundAlsoWhenAnotherModShowsTheRealName() {
        String line = Events.BAR + " \ue060\ue002 Colossal_Rat/Wall of Cheese: a: b";
        int[] at = Guild.head(line);
        assertEquals("\ue060\ue002", line.substring(at[0], at[1]));
        assertEquals("Colossal_Rat/Wall of Cheese", line.substring(at[2], at[3]));
        assertEquals("Colossal_Rat", Guild.user("Colossal_Rat/Wall of Cheese", null));
        assertEquals("Colossal_Rat", Guild.user("Wall of Cheese", "Wall of Cheese's real name is Colossal_Rat"));
        assertEquals("Wren", Guild.user("Wren", null));
        for (String other : List.of(Events.BADGE + " Wren has joined the guild, say hello!", "Wren: hi", Events.BADGE + " \ue060 no name")) assertNull(Guild.head(other));
    }
}
