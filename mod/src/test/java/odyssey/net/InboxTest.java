package odyssey.net;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class InboxTest {
    @Test void sparseFramesKeepOtherPeopleAndPermissionsIntact() {
        var inbox = new Inbox(text -> fail(text));
        var people = assertInstanceOf(Model.People.class, inbox.read("""
            {"type":"people","set":[{"id":"a","name":"Pip","look":{}},{"id":"b","name":"Jay","accounts":[]},
             {"id":"c","name":"Wren","accounts":[],"look":{},"role":{"label":"Officer"}}]}
            """));
        assertEquals(3, people.set().size());
        assertEquals(List.of(), people.set().get(0).accounts());
        assertEquals(Map.of(), people.set().get(1).look());
        assertEquals(List.of(), people.set().get(2).role().colors());
        var access = assertInstanceOf(Model.Access.class, inbox.read("""
            {"type":"access","state":"member","person":"a","relay":{"grant":8,"guild":"g"}}
            """));
        assertEquals(List.of(), access.grant().roster());
        assertNull(access.accounts());
        var me = assertInstanceOf(Model.Me.class, inbox.read("""
            {"type":"me","level":4}
            """));
        assertEquals(Map.of(), me.look());
        assertEquals(4, me.level());
    }

    @Test void warningsAreBoundedAndOnlyUseKnownNames() {
        var log = new ArrayList<String>();
        var inbox = new Inbox(log::add);
        for (int i = 0; i < 10; i++) {
            assertNull(inbox.read("{\"type\":\"private-value\"}"));
            assertNull(inbox.read("{\"type\":\"people\",\"set\":\"private-value\"}"));
            assertNull(inbox.read("{\"type\":\"access\",\"person\":\"private-value\"}"));
            assertNull(inbox.read("private-value"));
        }
        assertEquals(List.of("Skipped an unreadable people frame", "Skipped an unreadable access frame",
            "Skipped an unreadable server frame"), log);
    }

    private static String chat(long seq, String text, String fields) {
        return """
            {"type":"chat","source":"guild","id":"a","seq":%d,"text":"%s"%s}
            """.formatted(seq, text, fields);
    }

    @Test void expandedEmojiAndAttachmentOnlyTextAreAccepted() {
        var inbox = new Inbox();
        String expanded = "<:wave:910000000000000055>".repeat(150);
        assertEquals(expanded, ((Wire.Chat) inbox.read(chat(1, expanded, ""))).text());
        assertNotNull(inbox.read(chat(2, "x".repeat(4000), "")));
        assertNotNull(inbox.read(chat(3, "", ",\"files\":[{\"name\":\"a\",\"url\":\"https://cdn.discordapp.com/a\"}]")));
        assertThrows(IllegalArgumentException.class, () -> new Wire.Say("1", expanded, null));
    }

    @Test void unreadableFramesNeverBlockReplayOrFollowingMessages() {
        var inbox = new Inbox();
        assertNull(inbox.read(chat(23, "", "")));
        assertEquals(23, inbox.after());
        assertNull(inbox.read(chat(24, "x".repeat(4001), "")));
        assertEquals(24, inbox.after());
        assertNull(inbox.read(chat(24, "duplicate", "")));
        for (String type : List.of("access", "people", "me", "moment", "ack", "gone", "notice")) {
            assertNull(inbox.read("{\"type\":\"" + type + "\"}"), type);
            assertNull(inbox.read("{\"type\":\"" + type + "\","), type);
        }
        assertNull(inbox.read("{\"type\":\"later\"}"));
        assertNotNull(inbox.read(chat(25, "next", "")));
        assertEquals(25, inbox.after());
    }
}
