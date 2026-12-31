package odyssey.chat;

import java.util.ArrayList;
import java.util.List;
import odyssey.Brand;
import odyssey.net.Model;
import odyssey.net.Wire;
import odyssey.ui.Color;
import odyssey.ui.Theme;

public final class Lines {
    public static final int QUOTE = safe(Color.mix(0x9caecc, Theme.TEXT, .5));
    private static final int MARKER = safe(Color.mix(Brand.MAIN, Brand.ACCENT, .5));

    public record Span(String text, int color, String hint, String reply, List<Integer> gradient) {
        Span(String text, int color, String hint, String reply) { this(text, color, hint, reply, null); }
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

    static String name(String id, String fallback) {
        Model.Person person = id == null ? null : Model.current().people().get(id);
        return person == null ? fallback : person.name();
    }

    public static List<Integer> nameColors(Model.Role role) {
        if (role == null || role.colors().isEmpty() || !odyssey.settings.Settings.ROLE_COLORS.get()) return List.of();
        return role.colors().stream().map(color -> safe(Color.lift(color, 0x777d7c, 1.5))).toList();
    }

    public static List<Span> chat(Wire.Chat chat) {
        List<Span> line = new ArrayList<>();
        var quote = chat.reply();
        if (quote != null) {
            String preview = quote.text() == null ? "Message unavailable" : name(quote.from(), "Unknown") + ": " + quote.text().replace('\n', ' ');
            line.add(new Span("↳ " + preview + "\n", QUOTE, null, quote.text() == null ? null : quote.id()));
        }
        var sender = chat.from() == null ? null : Model.current().people().get(chat.from());
        var role = sender == null || !odyssey.settings.Settings.ROLE_COLORS.get() ? null : sender.role();
        String marker = switch (chat.source()) {
            case "discord" -> "◆";
            case "guild" -> "G";
            default -> sender != null && sender.guest() ? "Guest" : "◇";
        };
        boolean guild = "guild".equals(chat.source());
        line.add(new Span(marker + " ", MARKER, chat.source(), chat.id()));
        String author = name(chat.from(), chat.author() == null ? "Unknown" : chat.author());
        var colors = nameColors(role);
        line.add(new Span(author, colors.isEmpty() ? Brand.ACCENT : colors.getFirst(), role == null ? null : role.label(),
            chat.id(), colors.size() > 1 ? colors : null));
        line.add(new Span(": " + ItemCard.labels(chat), guild ? 0x55fffe : Theme.TEXT, null, null));
        return line;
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
        if (request == null || request instanceof Wire.Observed) return null;
        return switch (reason) {
            case "too_long" -> "That message is too long.";
            case "unavailable", "unknown_message" -> "That’s no longer available.";
            case "not_owned" -> "You don’t own that look.";
            case "already_owned" -> "You already own that look.";
            case "no_access" -> "No access right now.";
            case "slow_down" -> "Wait a moment.";
            case "too_expensive" -> "Too expensive.";
            case null, default -> request instanceof Wire.Say ? "Couldn’t send your message." : "Couldn’t do that.";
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
