package odyssey.chat;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import odyssey.Brand;
import odyssey.net.Model;
import odyssey.net.Wire;
import org.junit.jupiter.api.Test;

class ChannelTest {
    private static final Clock NOW = Clock.fixed(Instant.parse("2026-12-28T19:00:00Z"), ZoneId.of("Europe/Stockholm"));

    private static Model.Access access(String state) {
        return new Model.Access(state, "p", null, false, null, null, null);
    }

    @Test void theCountDropsGuestsThenMembersBeforeCrowdingTheChannelName() {
        var people = new java.util.HashMap<String, Model.Person>();
        for (int i = 0; i < 6; i++) {
            String id = "person" + i;
            var playing = new Model.Account(id, id, true, "WC1");
            people.put(id, new Model.Person(id, id, java.util.List.of(playing), null, null, java.util.Map.of(), i >= 4));
            var data = new Model.Snapshot(null, people, null, 0);
            if (i == 3) assertEquals("4 online", ChannelView.count(data, 20, String::length));
            if (i == 4) assertEquals("5 online · 1 guest", ChannelView.count(data, 20, String::length));
            if (i == 5) assertEquals("6 online · 2 guests", ChannelView.count(data, 20, String::length));
            assertEquals(i + 1 + " online", ChannelView.count(data, 8, String::length));
            assertEquals("", ChannelView.count(data, 7, String::length));
        }
    }

    @Test void onlineRequiresAWorldAndCountsEachPersonOnlyOnce() {
        var people = new java.util.HashMap<String, Model.Person>();
        var offline = new Model.Account("a", "A", true, null);
        var first = new Model.Account("b", "B", false, "WC1");
        var second = new Model.Account("c", "C", false, "WC2");
        people.put("d", new Model.Person("d", "D", java.util.List.of(), null, null, java.util.Map.of(), false));
        var visitor = new Model.Snapshot(access("guest"), people, null, 0);
        assertEquals("1 person", ChannelView.count(visitor, 20, String::length));
        var here = new Model.Account("d", "D", true, null, true);
        var gone = new Model.Account("e", "E", false, null, false);
        var told = new Model.Snapshot(visitor.access(), java.util.Map.of("p", new Model.Person("p", "P", java.util.List.of(gone, here), null, null, null, false), "q", new Model.Person("q", "Q", java.util.List.of(gone), null, null, null, false), "r", new Model.Person("r", "R", java.util.List.of(), null, null, null, false)), null, 0);
        assertEquals("1 online", ChannelView.count(told, 20, String::length));
        people.put("a", new Model.Person("a", "A", java.util.List.of(offline), null, null, java.util.Map.of(), false));
        people.put("b", new Model.Person("b", "B", java.util.List.of(offline, first, second), null, null, java.util.Map.of(), false));
        var member = new Model.Snapshot(access("member"), people, null, 0);
        assertEquals("1 online", ChannelView.count(member, 20, String::length));
        visitor = new Model.Snapshot(access("guest"), people, null, 0);
        assertEquals("3 people", ChannelView.count(visitor, 20, String::length));
        assertEquals("", ChannelView.count(visitor, 7, String::length));
    }

    @Test void theChannelNamesTheProblemAndUsesLocalTimeForGuestPasses() {
        assertEquals(Brand.NAME, Channel.label(Channel.Status.MEMBER, null, NOW));
        assertEquals(Brand.NAME + " · Offline", Channel.label(Channel.Status.OFFLINE, null, NOW));
        assertEquals(Brand.NAME + " · No access right now", Channel.label(Channel.Status.DENIED, null, NOW));
        assertEquals(Brand.NAME + " · Guest pass ended", Channel.label(Channel.Status.ENDED, null, NOW));
        assertEquals(Brand.NAME + " · Guest until 22:00", Channel.label(Channel.Status.GUEST, "2026-12-28T21:00:00Z", NOW));
        assertEquals(Brand.NAME + " · Guest until 29 Dec 00:30", Channel.label(Channel.Status.GUEST, "2026-12-28T23:30:00Z", NOW));
    }

    @Test void temporaryLossAndRecoveryKeepTheDraft() {
        var channel = new Channel();
        channel.select(true);
        channel.update(access("guest"));
        channel.edited("private");
        channel.update(access("none"));
        assertEquals(Channel.Status.DENIED, channel.status(true));
        assertFalse(channel.send("private", (body, reply) -> false));
        assertTrue(channel.guard("private"));
        channel.update(access("guest"));
        assertEquals(Channel.Status.GUEST, channel.status(true));
        assertEquals(Channel.Status.OFFLINE, channel.status(false));
        assertTrue(channel.guard("private"));
        channel.update(access("member"));
        assertEquals(Channel.Status.MEMBER, channel.status(true));
        assertTrue(channel.own("private"));
    }

    @Test void onlyTheEndNoticeMarksAPassEndedAndANewPassRestoresIt() throws Exception {
        var channel = new Channel();
        channel.select(true);
        channel.update(access("guest"));
        channel.edited("private");
        channel.update(access("none"));
        var examples = java.nio.file.Files.readString(java.nio.file.Path.of(System.getProperty("frames")));
        for (var frame : com.google.gson.JsonParser.parseString(examples).getAsJsonObject().getAsJsonArray("server"))
            if (Wire.read(frame.toString(), true) instanceof Wire.Notice notice) channel.update(notice);
        assertEquals(Channel.Status.ENDED, channel.status(true));
        assertTrue(channel.guard("private"));
        channel.update(access("guest"));
        assertEquals(Channel.Status.GUEST, channel.status(true));
        assertTrue(channel.guard("private"));
    }

    @Test void refusalsWaitForAnEmptyBoxAndNeverSwitchChannelsEarly() {
        var channel = new Channel();
        var first = new Wire.Say("1", "first", null);
        channel.refused(first);
        channel.refused(new Wire.Say("2", "second", "m"));
        assertFalse(channel.selected());
        assertNull(channel.opened("/g typed"));
        assertFalse(channel.selected());
        assertEquals("first", channel.opened(""));
        assertTrue(channel.selected());
        assertNull(channel.opened("existing"));
        assertEquals(Lines.reply("m") + "second", channel.opened(""));
        assertNull(channel.opened(""));
        channel.refused(first);
        channel.update(null);
        assertNull(channel.opened(""));
        assertEquals("Too expensive.", Lines.refusal(first, "too_expensive"));
    }

    @Test void aKickAndRejoinNeverChangeTheDestination() {
        var channel = new Channel();
        channel.select(true);
        assertFalse(channel.left(true, false));
        channel.edited("private");
        assertFalse(channel.send("private", (body, reply) -> false));
        assertTrue(channel.guard("private"));
        assertTrue(channel.own("private"));
        assertTrue(channel.send("private", (body, reply) -> body.equals("private")));
        assertTrue(channel.left(false, false));
        assertFalse(channel.own("private"));
        channel.select(true);
        assertTrue(channel.left(true, true));
        assertFalse(channel.left(true, true));
    }

    @Test void offlineDoesNotFallThroughToCommandsOrPublicChat() {
        var channel = new Channel();
        assertFalse(channel.own("hello"));
        channel.select(true);
        assertFalse(channel.own("/g public"));
        assertTrue(channel.own("hello"));
        channel.edited("hello");
        assertFalse(channel.send("hello", (text, reply) -> false));
        assertTrue(channel.guard("hello"));
        assertTrue(channel.guard("g hello"));
        assertFalse(channel.guard("g different"));
        String reply = Lines.reply("m01") + "yes";
        assertTrue(channel.send(reply, (text, id) -> text.equals("yes") && id.equals("m01")));
        channel.select(false);
        assertFalse(channel.guard("hello"));
    }
}
