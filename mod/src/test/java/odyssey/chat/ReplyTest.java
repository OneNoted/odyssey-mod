package odyssey.chat;

import static org.junit.jupiter.api.Assertions.*;

import odyssey.Brand;
import odyssey.net.Wire;
import odyssey.ui.Color;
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
        var say = new Wire.Say("a", "private", null);
        assertEquals("private", Lines.draft(say));
        assertEquals("That message is too long.", Lines.refusal(say, "too_long"));
        for (String code : ("no_access invalid invalid_id too_long slow_down unknown_message no_relay unknown_author unknown_actor "
            + "observer_inactive capability_missing membership_changed not_corroborated event_rate_limited internal_error unavailable "
            + "not_owned already_owned too_expensive").split(" ")) {
            String wording = Lines.refusal(say, code);
            assertFalse(wording.isBlank() || wording.contains(code));
        }
        assertEquals("Couldn’t send your message.", Lines.refusal(say, "future_code"));
        assertEquals("Wait a moment.", Lines.refusal(say, "slow_down"));
        assertEquals(Lines.reply("m") + "private", Lines.draft(new Wire.Say("b", "private", "m")));
    }

    @Test void channelAndDiscordUseTheThemeAndGuildKeepsItsOwnTone() {
        for (String source : java.util.List.of("channel", "discord", "guild")) {
            var chat = new Wire.Chat(2, "b", source, null, null, null, "Pip", "coming", "now", null, null, null, null);
            var spans = Lines.chat(chat);
            boolean guild = source.equals("guild");
            assertEquals(Lines.safe(Color.mix(Brand.MAIN, Brand.ACCENT, .5)), spans.getFirst().color());
            assertEquals(guild ? 0x55fffe : Lines.safe(Theme.TEXT), spans.getLast().color());
            for (var span : spans) assertNotEquals(5636095, span.color());
        }
    }

    @Test void onlyVisibleOriginalsAreQuotedAndEachReplyTargetsItsOwnMessage() {
        var quote = new Wire.Reply("a", "1", "At the dock");
        var spans = Lines.chat(chat(quote));
        assertEquals("a", spans.getFirst().reply());
        assertEquals(Lines.QUOTE, spans.getFirst().color());
        assertTrue(spans.getFirst().text().contains("At the dock"));
        assertEquals("b", spans.get(1).reply());
        assertTrue(spans.stream().map(Lines.Span::text).reduce("", String::concat).contains("Unknown: coming"), "someone who left and gave no name");
        var missing = Lines.chat(chat(new Wire.Reply("a", null, null))).getFirst();
        assertNull(missing.reply());
        assertFalse(missing.text().contains("dock"));
        assertNull(Lines.reply("bad id"));
        assertNull(Lines.reply("bad\ncommand"));
    }

    static Wire.Chat chat(Wire.Reply quote) {
        return new Wire.Chat(2, "b", "discord", "2", null, null, null, "coming", "now", quote, null, null, null);
    }
}
