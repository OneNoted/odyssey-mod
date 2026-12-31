package odyssey.chat;

import java.util.List;
import java.util.regex.Pattern;

public record Guild(String username, String visible, String body) {
    private static final Pattern USER = Pattern.compile("[a-zA-Z0-9_]{1,16}");
    private static final Pattern REAL = Pattern.compile("(.+)'s? real (?:user)?name is ([a-zA-Z0-9_]{1,16})");
    private static final Pattern MARKER = Pattern.compile("[\\p{Cf}\\x{e000}-\\x{f8ff}\\x{c0000}-\\x{dffff}]+ ");
    private static final Pattern HEAD = Pattern.compile("([\\x{e000}-\\x{f8ff}\\x{c0000}-\\x{dffff}]+ ){2}([^:\n]{1,64}):");

    public record Part(String text, int color, String hover, String insertion, List<Part> children) {
        public boolean aqua() { return Guild.aqua(color); }
        boolean leaf() { return children.isEmpty(); }
        boolean is(String value) { return leaf() && text.equals(value); }
        boolean glyphs() { return !text.isEmpty() && text.codePoints().allMatch(Guild::glyph); }
        public void append(StringBuilder out) { out.append(text); for (Part child : children) child.append(out); }
    }

    public static boolean aqua(int color) { return color >> 16 == 85 && (color & 65535) == 65535; }

    public static int[] head(String line) {
        var match = HEAD.matcher(line);
        return match.lookingAt() ? new int[] {match.start(1), match.end(1) - 1, match.start(2), match.end(2)} : null;
    }

    public static String user(String shown, String hover) {
        String real = real(shown, hover);
        return real != null ? real : shown.substring(0, shown.indexOf('/') < 0 ? shown.length() : shown.indexOf('/'));
    }

    private static boolean glyph(int c) { return c >= 0xe000 && c <= 0xf8ff || c >= 0xc0000 && c <= 0xdffff; }

    public static String real(String name, String hover) {
        String found = null;
        if (hover != null) for (String line : hover.split("\\R")) {
            var match = REAL.matcher(line);
            if (!match.matches() || !match.group(1).equals(name)) continue;
            if (found != null && !found.equalsIgnoreCase(match.group(2))) return null;
            found = match.group(2);
        }
        return found;
    }

    public static Guild parse(Part root) {
        List<Part> parts = root.children;
        if (!root.aqua() || !root.text.isEmpty() || parts.size() < 6 || !parts.getFirst().glyphs()
            || !parts.getFirst().leaf() || !parts.get(1).is(" ") || !parts.get(3).is(" ")) return null;
        Part rank = parts.get(2), name = parts.get(4);
        if (!rank.glyphs() || rank.children.size() != 1 || name.color != 0x00aaaa) return null;
        Part label = rank.children.getFirst();
        if (label.color != 0 || !label.glyphs() || !label.leaf()) return null;
        String username, visible;
        if (name.leaf() && name.text.endsWith(":")) {
            visible = username = name.text.substring(0, name.text.length() - 1);
            if (!USER.matcher(username).matches()) return null;
        } else {
            if (!name.text.isEmpty() || name.children.size() != 2 || !name.children.get(1).is(":")) return null;
            Part nick = name.children.getFirst();
            visible = nick.text;
            if (!nick.leaf() || visible.codePointCount(0, visible.length()) > 32 || (username = real(visible, nick.hover)) == null) return null;
        }
        StringBuilder raw = new StringBuilder();
        for (int i = 5; i < parts.size(); i++) parts.get(i).append(raw);
        String body = unwrap(raw.toString());
        return body == null ? null : new Guild(username, visible, body);
    }

    static String unwrap(String raw) {
        if (!raw.startsWith(" ") && !raw.startsWith("\n")) return null;
        String[] lines = raw.split("\n", -1);
        StringBuilder out = new StringBuilder(lines[0].isEmpty() ? "" : lines[0].substring(1));
        for (int i = 1; i < lines.length; i++) {
            var marker = MARKER.matcher(lines[i]);
            if (!marker.lookingAt() || marker.group().codePoints().noneMatch(Guild::glyph)) return null;
            String tail = lines[i].substring(marker.end());
            if (tail.isEmpty()) return null;
            int start = out.lastIndexOf(" ") + 1, end = tail.indexOf(' ');
            if (!out.isEmpty() && out.codePointCount(start, out.length()) + tail.codePointCount(0, end < 0 ? tail.length() : end) < 32) out.append(' ');
            out.append(tail);
        }
        return out.isEmpty() || out.codePointCount(0, out.length()) > 400 || out.chars().anyMatch(c -> c == '§' || Character.isISOControl(c)) ? null : out.toString();
    }
}
