package odyssey.chat;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import odyssey.net.Lists;
import odyssey.net.Model;
import odyssey.net.Wire;
import odyssey.settings.Settings;

public final class Pings {
    public enum Sound { QUIET, NAME, ROLE }
    public record Match(String replacement, String label) {}

    public record Mention(int start, int end, List<Integer> colors, boolean mine) {}

    private static boolean word(int code) { return code == '_' || Character.isLetterOrDigit(code); }

    private static boolean matches(String text, int start, String label) {
        if (label == null || label.isBlank() || !text.regionMatches(true, start, label, 0, label.length())) return false;
        int end = start + label.length();
        return end == text.length() || !word(text.codePointAt(end));
    }

    public static List<Mention> mentions(String text, Model.Snapshot people, Wire.Chat chat) {
        if (text.indexOf('@') < 0) return List.of();
        var result = new ArrayList<Mention>();
        var self = people.self();
        boolean only = chat.text().indexOf('@') == chat.text().lastIndexOf('@');
        for (int at = text.indexOf('@'); at >= 0; at = text.indexOf('@', at + 1)) {
            if (at > 0 && word(text.codePointBefore(at))) continue;
            int start = at + 1;
            String name = "";
            Model.Role role = null;
            boolean mine = false;
            for (var person : people.people().values()) {
                var rank = person.role();
                if (rank != null && matches(text, start, rank.label()) && rank.label().length() > name.length()) {
                    name = rank.label();
                    role = rank;
                    mine = self != null && rank.equals(self.role());
                }
                if (matches(text, start, person.name()) && person.name().length() >= name.length()) {
                    name = person.name();
                    role = rank;
                    mine = person == self;
                }
            }
            if (name.isEmpty()) continue;
            result.add(new Mention(at, start + name.length(), Lines.nameColors(role), Boolean.TRUE.equals(chat.ping()) && (mine || only)));
            at += name.length();
        }
        return result;
    }

    public static Sound sound(String text, String name, boolean role, int hour) {
        if (Settings.PING_VOLUME.get() == 0 || Settings.QUIET_HOURS.get() && (hour >= 23 || hour < 8)) return Sound.QUIET;
        if (role && Settings.ROLE_PING.get()) return Sound.ROLE;
        if (Settings.NAME_PING.get() && !name.isBlank() && Pattern.compile("(?i)(?<![a-z0-9_])" + Pattern.quote(name) + "(?![a-z0-9_])").matcher(text).find()) return Sound.NAME;
        return Sound.QUIET;
    }

    public static String suffix(String text) {
        int start = text.lastIndexOf(' ') + 1;
        if (start >= text.length() || text.charAt(start) != '@' && text.charAt(start) != ':') return "";
        String token = text.substring(start);
        return token.matches("[@:][A-Za-z0-9_]{0,32}") ? token.toLowerCase(Locale.ROOT) : "";
    }

    public static List<Match> matches(String token, Object result) {
        List<Match> matches = new ArrayList<>();
        if (result instanceof Lists.Ping[] pings) for (var ping : pings) {
            for (String alias : ping.aliases()) if (alias.matches("[a-z0-9_]{1,12}") && ("@" + alias).startsWith(token)) {
                matches.add(new Match("@" + alias, ping.name()));
                break;
            }
        }
        if (result instanceof Lists.EmojiList list) for (var emoji : list.emoji()) {
            if (emoji.name().matches("[A-Za-z0-9_]{1,32}") && (":" + emoji.name().toLowerCase(Locale.ROOT)).startsWith(token))
                matches.add(new Match(":" + emoji.name() + ":", ""));
        }
        return List.copyOf(matches);
    }

    private Pings() {}
}
