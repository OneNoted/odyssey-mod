package odyssey.net;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.Test;

class ProtocolTest {
    @Test void aGuestCanFindTheirGuildOnTheMapWithoutARelay() throws Exception {
        var frames = JsonParser.parseString(Files.readString(Path.of(System.getProperty("frames")))).getAsJsonObject();
        var guest = assertInstanceOf(Model.Access.class, Wire.read(frames.getAsJsonArray("server").get(1).toString(), true));
        var map = frames.getAsJsonObject("https").getAsJsonObject("GET /api/v3/territories");
        assertEquals(map.getAsJsonArray("guilds").get(0).getAsJsonObject().get("id").getAsString(), guest.guild());
        assertTrue(guest.guest());
        assertNull(guest.grant());
    }

    @Test void finishedPlayIsNotReportedAgainOnANewConnection() {
        var out = new Outbox();
        out.access(new Model.Access("member", "q", List.of(), true, null, null, null));
        var wear = Asks.wear("name", "name-dawn");
        assertTrue(out.add(wear) && out.add(Asks.finish("war")));
        assertSame(wear, out.next());
        out.replay();
        assertSame(wear, out.next());
        assertNull(out.next());
    }

    @Test void noPersonWhileTheGuildListIsStaleIsNotAnAccountChange() throws Exception {
        var frames = JsonParser.parseString(Files.readString(Path.of(System.getProperty("frames")))).getAsJsonObject();
        var access = new java.util.ArrayList<Model.Access>();
        for (var frame : frames.getAsJsonArray("stale_roster")) {
            var value = assertInstanceOf(Model.Access.class, Wire.read(frame.toString(), true));
            assertEquals(frame, JsonParser.parseString(value.write()));
            access.add(value);
        }
        var member = access.get(0);
        var unknown = access.get(1);
        var restored = access.get(2);
        assertNull(unknown.person());
        assertNull(unknown.guild());
        assertEquals(member.grant().guild(), member.guild());
        assertEquals(member.person(), restored.person());
        assertNotEquals(member.grant().grant(), restored.grant().grant());
        var other = new Model.Access("member", "q", List.of(), true, null, null, null);
        var unlinked = new Model.Access("unlinked", null, null, null, null, null, null);
        for (var next : List.of(restored, other, unlinked)) {
            var out = new Outbox();
            var channel = new odyssey.chat.Channel();
            out.access(member);
            channel.update(member);
            var say = new Wire.Say("1", "private", null);
            assertTrue(out.add(say));
            assertSame(say, out.next());
            channel.update(unknown);
            var drafts = out.access(unknown);
            assertEquals(List.of(say), drafts);
            drafts.forEach(channel::refused);
            channel.update(unknown);
            channel.update(next);
            out.access(next);
            out.replay();
            assertNull(out.next());
            assertEquals(next == restored ? "private" : null, channel.opened(""));
        }
    }

    @Test void plannedRestartResetsTheDelayAndStaysBelowOneSecondForTenSeconds() {
        var retry = new Bridge.Backoff();
        for (int i = 0; i < 10; i++) retry.limit(false, i);
        assertEquals(60000, retry.limit(false, 10));
        assertEquals(1000, retry.limit(true, 100));
        for (int i = 1; i < 40; i++) assertEquals(1000, retry.limit(i % 2 == 0, 100 + i * 250_000_000L));
        assertEquals(1000, retry.limit(false, 10_000_000_100L));
        assertEquals(2000, retry.limit(true, 11_000_000_100L));
        assertEquals(4000, retry.limit(true, 12_000_000_100L));
        for (int i = 0; i < 10; i++) retry.limit(true, 13_000_000_100L + i);
        assertEquals(60000, retry.limit(true, 90_000_000_100L));
        retry.stable();
        assertEquals(1000, retry.limit(false, 91_000_000_100L));
        assertEquals(1000, retry.limit(true, 92_000_000_100L));
        assertEquals(1000, retry.limit(true, 101_000_000_100L));
    }

    @Test void accessLossReturnsUnconfirmedTextInOrderWithoutAutomaticReplay() {
        var out = new Outbox();
        var channel = new odyssey.chat.Channel();
        var guest = new Model.Access("guest", "p", List.of(), false, null, null, null);
        var none = new Model.Access("none", "p", List.of(), false, null, null, null);
        var other = new Model.Access("guest", "other", List.of(), false, null, null, null);
        channel.update(guest);
        out.access(guest);
        var first = new Wire.Say("1", "one", null);
        var second = new Wire.Say("2", "two", null);
        var third = new Wire.Say("3", "three", null);
        for (var say : List.of(first, second, third)) assertTrue(out.add(say));
        assertEquals(first, out.next());
        assertEquals(second, out.next());
        var drafts = out.access(none);
        assertEquals(List.of(first, second, third), drafts);
        channel.update(none);
        drafts.forEach(channel::refused);
        assertTrue(out.access(none).isEmpty());
        channel.update(new Wire.Ack("2", true, 12L, null, null));
        out.access(guest);
        channel.update(guest);
        out.replay();
        assertNull(out.next());
        assertEquals("one", channel.opened(""));
        assertEquals("three", channel.opened(""));
        assertNull(channel.opened(""));
        out.add(first);
        channel.refused(third);
        assertTrue(out.access(other).isEmpty());
        channel.update(other);
        assertNull(channel.opened(""));
        assertNull(out.next());
    }

    @Test void proofBindsOriginAndRejectsLegacy() throws Exception {
        Server server = new Server("https://STAGING.example:443/", false);
        String id = "ICEiIyQlJicoKSorLC0uLzAxMjM0NTY3ODk6Ozw9Pj8", seed = "0123456789abcdef0123456789abcdef01234567";
        byte[] nonce = Base64.getUrlDecoder().decode("AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8");
        assertEquals("7bff08c9b1e4e2183edd67d0c6b70f66058c0235", server.proof(new Server.Challenge(id, seed, 60, 2), nonce));
        for (var c : List.of(new Server.Challenge(id, seed, 60, 1), new Server.Challenge(id, seed, 61, 2),
            new Server.Challenge("short", seed, 30, 2), new Server.Challenge(id, seed.toUpperCase(), 60, 2)))
            assertThrows(Server.Refusal.class, () -> server.proof(c, nonce));
        for (String url : List.of("http://127.0.0.1", "https://me@example.com", "https://example.com/p", "https://example.com?q"))
            assertThrows(IllegalArgumentException.class, () -> new Server(url, false));
    }

    @Test void guestsCanSendChannelMessagesButNeverGuildObservations() {
        var stale = new Model.Relay(7, "guild", List.of("Brannoc"));
        for (boolean visible : List.of(false, true)) {
            for (var relay : new Model.Relay[] {null, stale}) {
                var out = new Outbox();
                out.access(new Model.Access("guest", "p", List.of(), visible, relay, null, null));
                assertNull(out.grant());
                assertFalse(out.add(new Wire.Line("1", 7, "Brannoc", "Private", null)));
                assertFalse(out.add(new Wire.Event("2", 7, java.util.Map.of("kind", "join"), "Brannoc")));
                var message = new Wire.Say("3", "Meet at the docks", null);
                assertTrue(out.add(message));
                assertSame(message, out.next());
                assertNull(out.next());
            }
        }
    }

    @Test void noGrantMeansNoReaderOrQueuedGuildTextEvenWhenGuildChatIsVisible() {
        Outbox out = new Outbox();
        var grant = new Model.Relay(7, "guild", List.of("Wren"));
        var line = new Wire.Line("1", 7, "Wren", "hello", null);
        for (String state : List.of("guest", "none", "unlinked", "member")) {
            out.access(new Model.Access(state, "p", List.of(), true, null, null, null));
            assertNull(out.grant());
            assertFalse(out.add(line));
            assertNull(out.next());
        }
        var member = new Model.Access("member", "p", List.of(), true, grant, null, null);
        out.access(member);
        assertFalse(out.add(new Wire.Line("2", 7, "Other", "quiet", null)));
        assertTrue(out.add(line));
        assertEquals(line, out.next());
        assertNull(out.next());
        var say = new Wire.Say("3", "reply", "x");
        assertTrue(out.add(say));
        out.access(member);
        out.replay();
        assertSame(line, out.next());
        assertSame(say, out.next());
        out.access(new Model.Access("guest", "p", List.of(), true, grant, null, null));
        out.replay();
        assertNull(out.grant());
        assertSame(say, out.next());
        assertNull(out.next());
        out.acknowledge(new Wire.Ack("3", true, 5L, null, null));
        out.replay();
        assertNull(out.next());
    }

    @Test void unlinkedSessionCanBecomeAMemberWithoutReconnecting() {
        assertEquals("/api/v1/auth/minecraft/challenge", Server.CHALLENGE);
        assertEquals("/api/v3/auth/minecraft/complete", Server.COMPLETE);
        Outbox queue = new Outbox();
        for (String url : List.of("https://discord.gg/example", "https://discord.com/channels/1/2", "https://discord.gg.attacker.test",
                "https://discord.com@localhost", "http://discord.com", "https://discord.com:8888", "bad url")) {
            var access = new Model.Access("unlinked", null, null, null, null, null, url);
            assertEquals(url.startsWith("https://discord.gg/") || url.startsWith("https://discord.com/"), odyssey.chat.Lines.discord(access) != null);
            queue.access(access);
            assertFalse(queue.add(new Wire.Say("1", "hello", null)));
        }
        var member = new Model.Access("member", "p", List.of(), true, null, null, "https://discord.gg/example");
        assertNull(odyssey.chat.Lines.discord(member));
        queue.access(member);
        assertTrue(queue.add(new Wire.Say("1", "hello", null)));
    }

    @Test void aDelayedAccessFrameCannotRestoreTheGrantAfterLeaving() {
        Outbox out = new Outbox();
        var grant = new Model.Relay(7, "guild", List.of("Jay"));
        var member = new Model.Access("member", "p", List.of(), true, grant, null, null);
        out.access(member);
        assertTrue(out.add(new Wire.Line("1", 7, "Jay", "hello", null)));
        out.leave();
        out.access(member);
        out.replay();
        assertNull(out.grant());
        assertNull(out.next());
        var next = new Model.Relay(8, "guild", List.of("Jay"));
        out.access(new Model.Access("member", "p", List.of(), true, next, null, null));
        assertEquals(next, out.grant());
    }

    @Test void restartWithANewGrantReplaysOnlyThePrivateMessage() {
        var queue = new Outbox();
        var original = new Model.Relay(7, "guild", List.of("Jay"));
        queue.access(new Model.Access("member", "p", List.of(), true, original, null, null));
        assertTrue(queue.add(new Wire.Line("1", 7, "Jay", "hello", null)));
        assertTrue(queue.add(new Wire.Event("2", 7, java.util.Map.of("type", "member_joined", "player", "Jay"), null)));
        var say = new Wire.Say("3", "hello room", null);
        assertTrue(queue.add(say));
        while (queue.next() != null) {}
        var replacement = new Model.Relay(8, "guild", List.of("Jay"));
        queue.access(new Model.Access("member", "p", List.of(), true, replacement, null, null));
        queue.replay();
        assertSame(say, queue.next());
        assertNull(queue.next());
    }

    @Test void allNestedEventShapesRoundTripInTheNewEnvelope() throws Exception {
        Path examples = Path.of(System.getProperty("frames")).getParent().resolve("../v2");
        int seen = 0;
        try (var files = Files.newDirectoryStream(examples, "client_guild_event_*.json")) {
            for (var file : files) {
                var old = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                old.remove("v");
                old.addProperty("type", "event");
                old.addProperty("grant", 7);
                if (old.has("actor_username")) old.add("actor", old.remove("actor_username"));
                assertEquals(old, JsonParser.parseString(Wire.read(old.toString(), false).write()), file.toString());
                seen++;
            }
        }
        assertTrue(seen >= 18);
    }

    @Test void strictHostBoundary() {
        for (String good : List.of("  Play.Wynncraft.com.:25565 ", "play.wynncraft.com", "wynncraft.com", "play.wynncraft.net", "wynncraft.net"))
            assertTrue(Bridge.eligible(good), good);
        for (String bad : List.of("", "wynncraft", "wynncraft.org", ".wynncraft.com", "evilwynncraft.com", "wynncraft.com.evil", "play.wynncraft.com.evil", "play..wynncraft.com",
            "play.wynncraft.com..", "play.wynncraft.com:65536", "play.wynncraft.com:0", "wynncraft.net:1:2"))
            assertFalse(Bridge.eligible(bad), bad);
    }

    @Test
    void progressKeepsEveryField() {
        for (String frame : List.of(
            "{\"type\":\"moment\",\"kind\":\"progress\",\"id\":\"e10\",\"icon\":\"guild\",\"text\":\"Guild XP\",\"by\":1200000,\"done\":4000000000,\"goal\":5000000000,\"guild\":true}",
            "{\"type\":\"moment\",\"kind\":\"progress\",\"id\":\"d41\",\"icon\":\"raid\",\"text\":\"Two guild raids\",\"by\":1,\"done\":2,\"goal\":2,\"guild\":false,\"preview\":true}",
            "{\"type\":\"moment\",\"kind\":\"card\",\"id\":\"d43\",\"text\":\"One cave\"}")) {
            var moment = assertInstanceOf(Model.Moment.class, Wire.read(frame, true));
            assertEquals(JsonParser.parseString(frame), JsonParser.parseString(moment.write()));
        }
    }

    @Test
    void guildXpBeyondThirtyTwoBitsIsRead() {
        String me = "{\"type\":\"me\",\"level\":3,\"coins\":null,\"cards\":[{\"id\":\"d1\",\"icon\":\"guild\",\"text\":\"Guild XP\",\"done\":4199999999,\"goal\":5000000000}],\"look\":{}}";
        var card = assertInstanceOf(Model.Me.class, Wire.read(me, true)).cards().getFirst();
        assertEquals(4_199_999_999L, card.done());
        assertEquals(5_000_000_000L, card.goal());
        var events = (Lists.Events) Lists.Page.EVENTS.decode("{\"events\":[{\"id\":\"e1\",\"text\":\"Guild XP\",\"icon\":\"guild\",\"pay\":40,\"people\":3,\"joined\":true,\"goal\":{\"done\":4199999999,\"goal\":5000000000}}]}");
        assertEquals(new Lists.Goal(4_199_999_999L, 5_000_000_000L), events.events().getFirst().goal());
    }

    @Test
    void aQuestKeepsEveryField() {
        String me = """
            {"type":"me","level":21,"xp":42350,"from":42000,"to":46200,"coins":540,"quests":[
            {"id":"d41","kind":"daily","icon":"raid","text":"Complete 2 guild raids","done":3,"goal":2,"ends_at":"2026-12-29T00:00:00Z","state":"paid","coins":10,"note":"May count after you log out."},
            {"id":"d42","kind":"daily","icon":"world","text":"Finish 3 world events","done":0,"goal":3,"ends_at":"2026-12-29T00:00:00Z","state":"open","coins":10,"can_swap":true},
            {"id":"w1","kind":"weekly","icon":"raid","text":"Complete 8 guild raids","done":2,"goal":8,"other":{"text":"Be around on 4 days","done":1,"goal":4},"ends_at":"2027-01-04T00:00:00Z","state":"open","coins":80},
            {"id":"g1","kind":"guild","icon":"guild","text":"Earn 5B guild XP together","done":4199999999,"goal":5000000000,"people":12,"ends_at":"2027-01-04T00:00:00Z","state":"settling"}],"look":{}}""";
        var read = assertInstanceOf(Model.Me.class, Wire.read(me, true));
        assertEquals(JsonParser.parseString(me), JsonParser.parseString(read.write()));
        assertEquals(4_199_999_999L, read.quests().getLast().done());
        assertEquals("Be around on 4 days", read.quests().get(2).other().text());
        assertEquals(java.util.Arrays.asList(null, true, null, null), read.quests().stream().map(Model.Quest::can_swap).toList());
        assertNull(read.quests().getLast().coins());
        var off = assertInstanceOf(Model.Me.class, Wire.read("{\"type\":\"me\",\"level\":null,\"coins\":null,\"quests\":null,\"look\":{}}", true));
        assertNull(off.quests());
        assertNull(odyssey.level.Progress.of(off).cards());
        assertEquals(2, odyssey.level.Progress.of(read).cards().size());
        for (var state : java.util.Map.of("open", false, "settling", false, "finished", true, "paid", true).entrySet()) {
            var now = assertInstanceOf(Model.Me.class, Wire.read(me.replaceFirst("\"state\":\"paid\"", "\"state\":\"" + state.getKey() + "\""), true));
            assertEquals(state.getValue(), odyssey.level.Progress.of(now).cards().getFirst().paid(), state.getKey());
        }
    }
}
