package odyssey.chat;

import java.util.ArrayList;
import java.util.List;
import odyssey.Brand;
import odyssey.net.Model;
import odyssey.net.Wire;
import odyssey.settings.Settings;
import odyssey.ui.Color;
import odyssey.ui.Theme;

public final class Lines {
    public static final int QUOTE = safe(Color.mix(0x9caecc, Theme.TEXT, .5));
    public static final int AQUA = 0x55fffe, NAME = 0x00aaaa;
    private static final List<Integer> PLAIN = List.of(0xa0a0a0);

    public record Badge(String label, List<Integer> colors) {}

    public record Span(String text, int color, String reply, List<Integer> gradient) {
        public Span { text = clean(text); color = safe(color); }
    }

    public static int safe(int color) {
        int rgb = color & 0xffffff;
        return rgb >> 16 == 85 && (rgb & 65535) == 65535 ? 0x55fffe : rgb;
    }

    public static String clean(String text) {
        StringBuilder out = new StringBuilder();
        text.codePoints().filter(c -> c != '§' && (c < 0xc0000 || c > 0xdffff) && (c < 0xe000 || c > 0xf8ff)).forEach(out::appendCodePoint);
        return out.toString();
    }

    private static Model.Person person(String id, String player) { return id != null ? Model.current().people().get(id) : player == null ? null : Model.current().named(player); }

    private static Model.Person sender(Wire.Chat chat) { return person(chat.from(), "guild".equals(chat.source()) ? chat.author() : null); }

    public static List<Integer> nameColors(Model.Role role) {
        if (role == null || role.colors().isEmpty() || !Settings.ROLE_COLORS.get()) return List.of();
        return role.colors().stream().map(color -> safe(Color.lift(color, 0x777d7c, 1.5))).toList();
    }

    public static Badge badge(Wire.Chat chat) {
        var sender = sender(chat);
        if (sender != null && sender.guest()) return new Badge("Guest", PLAIN);
        var colors = sender == null ? List.<Integer>of() : nameColors(sender.role());
        if (!colors.isEmpty()) return new Badge(sender.role().label(), colors);
        return chat.rank() == null ? null : new Badge(chat.rank(), PLAIN);
    }

    private static Span name(Model.Person person, String text, String reply, int plain) {
        var colors = person == null ? List.<Integer>of() : nameColors(person.role());
        return new Span(text, colors.isEmpty() ? plain : colors.getFirst(), reply, colors.size() > 1 ? colors : null);
    }

    public static List<Span> quote(Wire.Reply quote) {
        if (quote.text() == null) return List.of(new Span("Message unavailable", QUOTE, null, null));
        var author = person(quote.from(), quote.author());
        String shown = quote.author() != null ? quote.author() : author == null ? null : author.name();
        var words = new Span(quote.text().replace('\n', ' '), QUOTE, quote.id(), null);
        return shown == null ? List.of(words) : List.of(name(author, shown + " ", quote.id(), NAME), words);
    }

    public static List<Span> chat(Wire.Chat chat) {
        var sender = sender(chat);
        String author = sender != null && chat.from() != null ? sender.name() : chat.author() == null ? "Unknown" : chat.author();
        return List.of(name(sender, author, chat.id(), NAME), new Span(": " + ItemCard.labels(chat), "channel".equals(chat.source()) ? Theme.TEXT : AQUA, null, null));
    }

    public static String face(Wire.Reply quote) {
        var author = person(quote.from(), quote.author());
        return author == null || author.accounts().isEmpty() ? null : author.accounts().getFirst().uuid();
    }

    public record Shade(List<Integer> colors, double offset) {
        public int rgb(double phase) {
            double position = (1 - Math.abs(1 - (offset + phase) % 2)) * (colors.size() - 1);
            int start = (int) position;
            int a = colors.get(start), b = colors.get(Math.min(start + 1, colors.size() - 1));
            int rgb = 0;
            for (int shift = 0; shift <= 16; shift += 8) {
                int lo = a >> shift & 255, hi = b >> shift & 255;
                rgb |= (int) Math.round(lo + (hi - lo) * (position - start)) << shift;
            }
            return safe(rgb);
        }
    }

    public static void gradient(String text, List<Integer> colors, java.util.function.BiConsumer<String, Shade> append) {
        int count = text.codePointCount(0, text.length());
        for (int i = 0, at = 0; i < count; i++) {
            int next = at + Character.charCount(text.codePointAt(at));
            append.accept(text.substring(at, next), new Shade(colors, (double) i / Math.max(1, count - 1)));
            at = next;
        }
    }

    public static java.net.URI discord(Model.Access access) {
        if (access == null || !"unlinked".equals(access.state()) || access.link() == null) return null;
        try {
            var uri = java.net.URI.create(access.link());
            if ("https".equalsIgnoreCase(uri.getScheme()) && ("discord.com".equalsIgnoreCase(uri.getRawAuthority())
                || "discord.gg".equalsIgnoreCase(uri.getRawAuthority()))) return uri;
        } catch (IllegalArgumentException ignored) {}
        return null;
    }

    public static String refusal(Wire.Request request, String reason) {
        if (request == null || request instanceof Wire.Observed || request instanceof Wire.Action action && action.report()) return null;
        return switch (reason) {
            case "too_long" -> "That message is too long.";
            case "unavailable", "unknown_message" -> "That isn't available anymore.";
            case "not_owned" -> "You don't own that look.";
            case "already_owned" -> "You already own that look.";
            case "no_access" -> "You don't have access to this chat.";
            case "slow_down" -> "You're sending too fast. Wait a few seconds.";
            case "too_expensive" -> "Too expensive.";
            case null, default -> request instanceof Wire.Say ? "Your message wasn't sent." : "That didn't work. Try again.";
        };
    }

    public static String draft(Wire.Say say) {
        return say.reply_to() == null ? say.text() : reply(say.reply_to()) + say.text();
    }

    public static String reply(String id) {
        return id != null && id.matches("[a-zA-Z0-9_-]{1,80}") ? "/" + Brand.COMMAND + " reply " + id + " " : null;
    }

    private Lines() {}
}
