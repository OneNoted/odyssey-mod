package odyssey.chat;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import odyssey.chat.Guild.Part;

public final class Events {
    public static final String BADGE = "\udaff\udffc\ue006\udaff\udfff\ue002\udaff\udffe";
    public static final String BAR = "\udaff\udffc\ue001\udb00\udc06";
    private static final String NAME = "([A-Za-z0-9_ ]{1,32})", GUILD = "([A-Za-z ]{1,32})";
    private static final String RANK = "(Recruit|Recruiter|Captain|Strategist|Chief|Owner)";
    private static final String NUMBER = "([1-9][0-9]{0,3})";
    private static final String RESOURCE = "([1-9][0-9]{0,9}) (Emeralds?|Ore|Wood|Fish|Crops?)";
    private static final String LABEL = "([^\\p{Cc}\\p{Cf}\\p{Co}\\p{Cs}§\\u2028\\u2029\\ufe00-\\ufe0f]{1,64})";
    private static final Map<String, String> ICONS = Map.of("Ⓑ ", "Ore", "Ⓒ ", "Wood", "Ⓚ ", "Fish", "Ⓙ ", "Crop", "", "Emerald");
    private record Rule(String type, Pattern match, String[] keys) {
        Rule(String type, String words, String fields) { this(type, Pattern.compile(NAME + words), fields.split(" ")); }
    }
    private static final Rule[] RULES = {
        new Rule("member_joined", " has joined the guild, say hello!", "player"),
        new Rule("member_left", " has left the guild", "player"),
        new Rule("member_kicked", " has kicked " + NAME + " from the guild", "actor player"),
        new Rule("member_invited", " has invited " + NAME + " to the guild", "actor player"),
        new Rule("member_uninvited", " has uninvited " + NAME + " from the guild", "actor player"),
        new Rule("rank_changed", " has set " + NAME + " guild rank from " + RANK + " to " + RANK, "actor player from to"),
        new Rule("alliance_formed", " formed an alliance with " + GUILD, "actor guild"),
        new Rule("alliance_revoked", " revoked the alliance with " + GUILD, "actor guild"),
        new Rule("bank_deposit", " deposited " + NUMBER + "x " + LABEL + " to the Guild Bank \\( ?Everyone\\)", "player count item"),
        new Rule("bank_withdrawal", " withdrew " + NUMBER + "x " + LABEL + " from the Guild Bank \\( ?Everyone\\)", "player count item"),
        new Rule("member_rewarded", " rewarded " + LABEL + " to " + NAME, "actor reward player"),
        new Rule("tribute_scheduled", " scheduled (Ⓑ |Ⓒ |Ⓚ |Ⓙ |)" + RESOURCE + " per hour to " + GUILD, "sender icon amount resource guild"),
        new Rule("resource_gifted", " gifted (Ⓑ |Ⓒ |Ⓚ |Ⓙ |)" + RESOURCE + " to " + GUILD, "sender icon amount resource guild"),
        new Rule("territory_upgrades_changed", " changed " + NUMBER + " upgrades on " + LABEL, "actor count territory"),
        new Rule("territory_bonuses_changed", " changed " + NUMBER + " bonuses on " + LABEL, "actor count territory"),
        new Rule("territory_bonus_set", " set " + LABEL + " bonus to level (0|[1-9][0-9]{0,2}) on " + LABEL, "actor bonus level territory"),
        new Rule("territory_loadout_applied", " applied the loadout " + LABEL + " on " + LABEL, "actor loadout territory")
    };

    static Map<String, Object> match(String text) {
        if (text.length() > 256) return null;
        for (String token : new String[]{" has kicked ", " has set ", " has invited ", " has uninvited ", " on ", " rewarded ", " to ",
            " applied the loadout ", " changed ", " gifted ", " scheduled ", " formed an alliance with ", " revoked the alliance with "})
            if (text.indexOf(token) != text.lastIndexOf(token) && !(token.equals(" to ") && text.contains(" guild rank from "))) return null;
        for (Rule rule : RULES) {
            var match = rule.match.matcher(text);
            if (!match.matches()) continue;
            Map<String, Object> fields = new HashMap<>();
            fields.put("type", rule.type);
            for (int i = 0; i < rule.keys.length; i++) {
                String key = rule.keys[i], value = match.group(i + 1);
                if (!key.equals("icon") && (!value.equals(value.strip()) || value.contains("  "))) return null;
                if ((key.equals("player") || key.equals("actor") || key.equals("sender")) && value.equalsIgnoreCase("you")) return null;
                switch (key) {
                    case "level", "count", "amount" -> {
                        long n = Long.parseLong(value);
                        if (n > Integer.MAX_VALUE || rule.type.startsWith("territory") && key.equals("count") && n < 2) return null;
                        fields.put(key, n);
                    }
                    case "resource" -> {
                        String base = ICONS.get(fields.remove("icon"));
                        boolean plural = base.equals("Crop") || base.equals("Emerald");
                        if (!value.equals(base + (plural && !fields.get("amount").equals(1L) ? "s" : ""))) return null;
                        fields.put(key, base.toLowerCase(Locale.ROOT) + (plural ? "s" : ""));
                    }
                    case "from", "to" -> fields.put(key, value.toLowerCase(Locale.ROOT));
                    default -> fields.put(key, value);
                }
            }
            return fields.containsKey("from") && fields.get("from").equals(fields.get("to")) ? null : fields;
        }
        return null;
    }

    public record Parsed(Map<String, Object> fields, String actor, boolean departure) {}

    public static Parsed parse(Part root, String self, java.util.function.Function<String, String> alias) {
        Part leading = root;
        int color = root.color();
        while (leading.text().isEmpty() && !leading.children().isEmpty()) {
            leading = leading.children().getFirst();
            if (leading.color() != -1) color = leading.color();
        }
        StringBuilder all = new StringBuilder();
        root.append(all);
        String raw = all.toString();
        if (color == 0x00aaaa && raw.matches("You have (left|joined) [a-zA-Z ]{1,32}!")) return new Parsed(Map.of(), null, true);
        if (!leading.aqua() && !(leading.color() == -1 && root.aqua())) return null;
        int start = raw.startsWith(BADGE + " ") ? BADGE.length() + 1 : raw.startsWith(BAR + " ") ? BAR.length() + 1 : -1;
        if (start < 0) return null;
        String body = raw.substring(start).replace("\n" + BAR + " ", " ").replaceAll(" +", " ");
        var fields = match(body);
        if (fields == null) return null;
        String actor = (String) fields.getOrDefault("actor", fields.getOrDefault("sender", fields.get("player")));
        boolean ambiguous = fields.containsKey("guild");
        Part at = span(root, start);
        String hover = null, inserted = null;
        if (at != null && at.is(actor)) {
            hover = Guild.real(actor, at.hover());
            inserted = at.insertion();
            if (inserted != null && !inserted.matches("[a-zA-Z0-9_]{1,16}")) inserted = null;
        }
        String hint = hover != null ? hover : ambiguous ? null : inserted != null ? inserted : alias.apply(actor);
        if (hover != null && inserted != null && !hover.equalsIgnoreCase(inserted)) hint = null;
        String player = (String) fields.get("player");
        boolean leave = false;
        if ("member_left".equals(fields.get("type"))) leave = self.equalsIgnoreCase(hint != null ? hint : player);
        if ("member_kicked".equals(fields.get("type"))) {
            Part target = span(root, start + actor.length() + " has kicked ".length());
            String real = target == null || !target.is(player) ? null : Guild.real(player, target.hover());
            if (real == null) real = alias.apply(player);
            leave = self.equalsIgnoreCase(real != null ? real : player);
        }
        return new Parsed(fields, hint, leave);
    }

    private static Part span(Part part, int offset) {
        if (offset == 0 && !part.text().isEmpty()) return part;
        offset -= part.text().length();
        for (var child : part.children()) {
            var text = new StringBuilder();
            child.append(text);
            if (offset < text.length()) return span(child, offset);
            offset -= text.length();
        }
        return null;
    }

    private Events() {}
}
