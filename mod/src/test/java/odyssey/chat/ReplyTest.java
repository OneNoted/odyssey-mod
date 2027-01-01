package odyssey.chat;

import static org.junit.jupiter.api.Assertions.*;

import odyssey.net.Model;
import odyssey.net.Wire;
import odyssey.ui.Theme;
import org.junit.jupiter.api.Test;

class ReplyTest {
    @Test void gradientSpansAllStopsAndKeepsSupplementaryCharactersTogether() {
        var colors = new java.util.ArrayList<Integer>();
        var text = new StringBuilder();
        Lines.gradient("W🜁ren", java.util.List.of(0xff0000, 0x00ff00, 0x0000ff), (glyph, color) -> {
            colors.add(color.rgb(0));
            text.append(glyph);
        });
        assertEquals("W🜁ren", text.toString());
        assertEquals(java.util.List.of(0xff0000, 0x808000, 0x00ff00, 0x008080, 0x0000ff), colors);
        var tint = new Lines.Shade(java.util.List.of(0xff0000, 0x00ff00, 0x0000ff), 0);
        assertEquals(0x0000ff, tint.rgb(1));
        assertEquals(0x00ff00, tint.rgb(1.5));
        assertEquals(0xff0000, tint.rgb(2));
        assertEquals(0x55fffe, new Lines.Shade(java.util.List.of(0x54ffff, 0x56ffff), 0).rgb(.5));
        colors.clear();
        Lines.gradient("ABC", java.util.List.of(0x000000, 0xffffff), (glyph, color) -> colors.add(color.rgb(0)));
        assertEquals(java.util.List.of(0, 0x808080, 0xffffff), colors);
    }

    @Test void deletionRedactsAllCopiesOfTheQuoteAndLaterArrivals() {
        var redactions = new Redactions<StringBuilder>((text, quote) -> {
            text.setLength(0);
            text.append(quote ? "Message unavailable" : "Message deleted");
        });
        var original = new StringBuilder("private");
        var first = new StringBuilder("private");
        var second = new StringBuilder("private");
        var late = new StringBuilder("private");
        var unrelated = new StringBuilder("public");
        redactions.watch("a", original, false);
        redactions.watch("a", first, true);
        redactions.watch("a", second, true);
        redactions.watch("b", unrelated, false);
        redactions.remove("a");
        redactions.watch("a", late, true);
        assertTrue(redactions.missing("a"));
        assertEquals("Message deleted", original.toString());
        for (var quote : java.util.List.of(first, second, late)) assertEquals("Message unavailable", quote.toString());
        assertEquals("public", unrelated.toString());
    }

    @Test void neverShowRelayErrorsOrRawCodesAndRestoreTheDestination() {
        assertNull(Lines.refusal(new Wire.Line("a", 1, "Wren", "hello", null), "unknown_author"));
        assertNull(Lines.refusal(new Wire.Event("a", 1, java.util.Map.of(), "Wren"), "no_relay"));
        assertNull(Lines.refusal(odyssey.net.Asks.finish("war"), "unavailable"));
        var say = new Wire.Say("a", "private", null);
        assertEquals("private", Lines.draft(say));
        assertEquals("That message is too long.", Lines.refusal(say, "too_long"));
        for (String code : ("no_access invalid invalid_id too_long slow_down unknown_message no_relay unknown_author unknown_actor "
            + "observer_inactive capability_missing membership_changed not_corroborated event_rate_limited internal_error unavailable "
            + "not_owned already_owned too_expensive").split(" ")) {
            String wording = Lines.refusal(say, code);
            assertFalse(wording.isBlank() || wording.contains(code));
        }
        assertEquals("Your message wasn't sent.", Lines.refusal(say, "future_code"));
        assertEquals("You're sending too fast. Wait a few seconds.", Lines.refusal(say, "slow_down"));
        assertEquals(Lines.reply("m") + "private", Lines.draft(new Wire.Say("b", "private", "m")));
    }

    @Test void guildAndDiscordShareTheGuildsToneAndNobodyLooksLikeAGuildPacket() {
        for (String source : java.util.List.of("channel", "discord", "guild")) {
            var spans = Lines.chat(new Wire.Chat(2, "b", source, null, null, null, "Pip", "coming", "now", null, null, null, null, null, null));
            assertEquals(source.equals("channel") ? Lines.safe(Theme.TEXT) : Lines.AQUA, spans.getLast().color());
            assertEquals("Pip: coming", spans.stream().map(Lines.Span::text).reduce("", String::concat));
            for (var span : spans) assertNotEquals(5636095, span.color());
        }
    }

    @Test void theBadgeIsTheDiscordRankThenTheGameRankAndGuestsSayGuest() {
        var warden = new Model.Role("Warden", java.util.List.of(0xf0b242));
        Model.accept(new Model.People(true, java.util.List.of(new Model.Person("1", "Wren", java.util.List.of(new Model.Account("u", "Brannoc", true, null)), warden, null, null, false), new Model.Person("2", "Pip", null, null, null, null, true)), null));
        assertEquals("Warden", badge("1", "captain").label());
        assertEquals("Guest", badge("2", null).label());
        assertEquals("captain", badge(null, "captain").label());
        var line = new Wire.Chat(2, "b", "guild", null, null, null, "Brannoc", "coming", "now", null, null, null, null, "Dune", "captain");
        assertEquals("Warden", Lines.badge(line).label());
        assertEquals("Brannoc", Lines.chat(line).getFirst().text());
        assertEquals("Ysolde ", Lines.quote(new Wire.Reply("a", null, "At the dock", "Ysolde")).getFirst().text());
        assertNull(badge(null, null));
        assertEquals("Wren ", Lines.quote(new Wire.Reply("a", "1", "At the dock", null)).getFirst().text());
        Model.reset();
    }

    private static Lines.Badge badge(String from, String rank) { return Lines.badge(new Wire.Chat(2, "b", "guild", from, null, null, "Pip", "coming", "now", null, null, null, null, "Dune", rank)); }

    @Test void onlyVisibleOriginalsAreQuotedAndEachReplyTargetsItsOwnMessage() {
        var words = Lines.quote(new Wire.Reply("a", "1", "At the\ndock", null));
        assertEquals("a", words.getLast().reply());
        assertEquals("At the dock", words.getLast().text());
        assertEquals("b", Lines.chat(chat(null)).getFirst().reply());
        assertTrue(Lines.chat(chat(null)).getFirst().text().contains("Unknown"), "someone who left and gave no name");
        var missing = Lines.quote(new Wire.Reply("a", null, null, null)).getFirst();
        assertNull(missing.reply());
        assertFalse(missing.text().contains("dock"));
        assertNull(Lines.reply("bad id"));
        assertNull(Lines.reply("bad\ncommand"));
    }

    static Wire.Chat chat(Wire.Reply quote) {
        return new Wire.Chat(2, "b", "discord", "2", null, null, null, "coming", "now", quote, null, null, null, null, null);
    }
}
