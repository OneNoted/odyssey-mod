package odyssey.lookup;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import odyssey.lookup.Catalogue.*;

final class Wynn {
    private static final Pattern MARKUP = Pattern.compile("<[^>]+>|[\\p{Co}\\x{d0000}-\\x{dffff}]");
    private static final JsonObject EMPTY = new JsonObject();
    private static final JsonArray NONE = new JsonArray();
    private static final Icon BLANK = new Icon("", 0, "", "");
    private final Map<String, String> labels = new HashMap<>();
    private final Map<String, String> strings = new HashMap<>();
    private record Place(String name, String type, int level) {}
    private final Map<Place, List<Source>> places = new LinkedHashMap<>();
    private final List<Entry> rows = new ArrayList<>();

    static List<Entry> parse(Feed feed, byte[] bytes) {
        try {
            Wynn w = new Wynn();
            JsonElement root = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
            if (feed == Feed.TERRITORIES || feed == Feed.SETS) {
                root.getAsJsonObject().entrySet().forEach(e -> w.named(feed, e.getKey(), e.getValue().getAsJsonObject()));
            } else {
                if (root.isJsonObject()) root = root.getAsJsonObject().get("results");
                for (JsonElement element : root.getAsJsonArray()) {
                    JsonObject o = element.getAsJsonObject();
                    switch (feed) {
                        case ITEMS -> w.item(o);
                        case RECIPES -> w.recipe(o);
                        case NODES -> w.place(w.label(str(o, "resource")), "Gathering", o);
                        case MARKERS -> w.place(str(o, "name"), w.label(str(o, "icon").replace(".png", "")), o);
                        default -> w.event(feed, o);
                    }
                }
            }
            w.places.forEach((p, sources) -> w.add(p.name, Kind.PLACE, p.type, p.level, List.of(), sources, List.of(), ""));
            return List.copyOf(w.rows);
        } catch (RuntimeException broken) {
            return List.of();
        }
    }

    private String pool(String s) { return strings.computeIfAbsent(s, k -> k); }
    private static JsonObject obj(JsonObject o, String k) { return o.has(k) && o.get(k).isJsonObject() ? o.getAsJsonObject(k) : EMPTY; }
    private static JsonArray array(JsonObject o, String k) { return o.has(k) && o.get(k).isJsonArray() ? o.getAsJsonArray(k) : NONE; }
    private static String str(JsonObject o, String k) { return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : ""; }
    private static int num(JsonObject o, String k) { return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsInt() : 0; }
    private static int whole(JsonObject o, String k) {
        try {
            return num(o, k);
        } catch (NumberFormatException changed) {
            return 0;
        }
    }

    private static String clean(String s) {
        return MARKUP.matcher(s).replaceAll("").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
            .replace("&quot;", "\"").replace("&#39;", "'").replace("&nbsp;", " ").strip();
    }

    private String label(String key) {
        return labels.computeIfAbsent(key, k -> {
            String s = k.replaceFirst("^(raw|base)(?=[A-Z0-9])", "").replaceFirst("Raw$", "")
                .replaceAll("([a-z])([A-Z])", "$1 $2").replace('_', ' ').toLowerCase(Locale.ROOT);
            return s.isEmpty() ? "" : Character.toUpperCase(s.charAt(0)) + s.substring(1);
        });
    }

    private Icon icon(JsonObject icon) {
        if (str(icon, "format").equals("skin")) return new Icon("", 0, "", str(icon, "value"));
        JsonObject v = obj(icon, "value"), data = obj(v, "customModelData");
        JsonArray range = array(data, "rangeDispatch"), select = array(data, "select");
        return new Icon(pool(str(v, "id")), range.isEmpty() ? num(v, "customModelData") : range.get(0).getAsInt(),
            select.isEmpty() ? "" : select.get(0).getAsString(), "");
    }

    private void stats(JsonObject fields, List<Stat> out, boolean percent) {
        fields.entrySet().forEach(e -> {
            String k = e.getKey();
            JsonElement v = e.getValue();
            int a = v.isJsonObject() ? num(v.getAsJsonObject(), "min") : v.getAsInt();
            int b = v.isJsonObject() ? num(v.getAsJsonObject(), "max") : a;
            if (a == 0 && b == 0) return;
            boolean pct = switch (k) {
                case "manaRegen", "manaSteal", "lifeSteal", "poison", "jumpHeight", "healthRegenRaw" -> false;
                case "damageFromMobs", "leveledXpBonus", "leveledLootBonus" -> true;
                default -> percent && !k.startsWith("raw");
            };
            boolean lower = k.endsWith("SpellCost") || k.endsWith("Requirement");
            out.add(new Stat(label(k), Math.min(a, b), Math.max(a, b), pct, lower ? a + b < 0 : a + b > 0));
        });
    }

    private void item(JsonObject o) {
        String name = pool(str(o, "displayName"));
        if (name.isBlank()) return;
        Kind kind = Kind.valueOf(str(o, "type").toUpperCase(Locale.ROOT));
        String rarity = str(o, "tier").toUpperCase(Locale.ROOT).replace("TIER_", "STAR");
        Tier tier = rarity.isEmpty() ? Tier.NONE : Tier.valueOf(rarity);
        var needs = new ArrayList<String>();
        var notes = new ArrayList<String>();
        var majors = new ArrayList<String>();
        var sources = new ArrayList<Source>();
        var base = new ArrayList<Stat>();
        var stats = new ArrayList<Stat>();
        JsonObject req = obj(o, "requirements");
        int level = whole(req, "level");
        req.entrySet().forEach(e -> {
            switch (e.getKey()) {
                case "skills" -> e.getValue().getAsJsonArray().forEach(v -> needs.add(label(v.getAsString())));
                case "classRequirement" -> needs.add(label(e.getValue().getAsString()));
                case "level" -> needs.add(pool("Level " + str(req, "level")));
                default -> needs.add(pool(label(e.getKey()) + " " + e.getValue().getAsString()));
            }
        });
        stats(obj(o, "base"), base, false);
        stats(obj(o, "identifications"), stats, true);
        stats(obj(o, "itemOnlyIDs"), stats, false);
        stats(obj(o, "consumableOnlyIDs"), stats, false);
        stats(obj(o, "ingredientPositionModifiers"), stats, true);
        obj(o, "majorIds").entrySet().forEach(e -> majors.add(pool(clean(e.getKey()) + " · " + clean(e.getValue().getAsString()))));
        for (String key : List.of("attackSpeed", "averageDps", "powderSlots", "gatheringSpeed", "durability", "restriction", "dropRestriction")) {
            String v = str(o, key);
            if (!v.isEmpty() && !v.equals("none") && !(key.equals("dropRestriction") && v.equals("normal")) && !v.equals("never"))
                notes.add(pool(label(key) + " " + label(v)));
        }
        JsonObject drop = obj(o, "dropMeta");
        if (!drop.isEmpty()) {
            String type = label(str(drop, "type"));
            for (var v : array(drop, "type")) type += (type.isEmpty() ? "" : " / ") + label(v.getAsString());
            String source = str(drop, "name");
            sources.add(source(source.isEmpty() ? type : source, type, array(drop, "coordinates")));
        }
        for (var v : array(o, "droppedBy")) {
            JsonObject mob = v.getAsJsonObject();
            String who = str(mob, "name");
            if (who.isBlank()) continue;
            JsonArray coords = array(mob, "coords");
            if (coords.isEmpty() || !coords.get(0).isJsonArray()) sources.add(source(who, "Mob", coords));
            else for (var point : coords) sources.add(source(who, "Mob", point.getAsJsonArray()));
        }
        for (Source s : sources) {
            var group = group(s, 0);
            if (!group.contains(s)) group.add(s);
        }
        if (kind == Kind.MATERIAL && name.contains(" "))
            sources.add(source(name.substring(0, name.lastIndexOf(' ')), "Gathering", NONE));
        JsonArray sets = array(o, "sets");
        String set = sets.isEmpty() ? str(o, "set") : sets.get(0).getAsString();
        String key = kind == Kind.MATERIAL && o.has("internalName") ? str(o, "internalName") : name;
        rows.add(new Entry(name, kind, tier, label(str(o, "subType")), level, icon(obj(o, "icon")),
            new Details(List.copyOf(needs), List.copyOf(base), List.copyOf(stats), List.copyOf(sources),
                List.copyOf(notes), List.copyOf(majors), pool(set), clean(str(o, "lore"))), key, level, emblem(o), str(o, "internalName").isEmpty() ? name : pool(str(o, "internalName"))));
    }

    private String emblem(JsonObject o) {
        StringBuilder out = new StringBuilder(str(o, "emblem"));
        for (var element : array(o, "elements")) out.append(' ').append(element.getAsString());
        return pool(out.toString());
    }

    private Source source(String name, String type, JsonArray xyz) {
        if (xyz.size() < 3 || xyz.get(0).getAsInt() == 99999) return new Source(pool(name), type, 0, 0, 0, false);
        return new Source(pool(name), type, xyz.get(0).getAsInt(), xyz.get(1).getAsInt(), xyz.get(2).getAsInt(), true, xyz.size() > 3 ? Math.max(0, xyz.get(3).getAsInt()) : 0);
    }

    private Source point(String name, String type, JsonObject o) {
        return new Source(pool(name), type, num(o, "x"), num(o, "y"), num(o, "z"), o.has("x") && o.has("z"));
    }

    private List<Source> group(Source s, int level) {
        return places.computeIfAbsent(new Place(s.name(), s.type(), level), k -> new ArrayList<>());
    }

    private void place(String name, String type, JsonObject o) {
        Source s = point(name, type, o);
        group(s, num(o, "level")).add(s);
    }

    private void add(String name, Kind kind, String sub, int level, List<String> needs, List<Source> sources, List<String> notes, String lore) {
        rows.add(new Entry(name, kind, Tier.NONE, sub, level, BLANK,
            new Details(List.copyOf(needs), List.of(), List.of(), List.copyOf(sources), List.copyOf(notes), List.of(), "", lore)));
    }

    private void recipe(JsonObject o) {
        String type = label(str(o, "type")), skill = label(str(o, "skill"));
        if (type.isEmpty() || skill.isEmpty()) return;
        int level = num(obj(o, "level"), "minimum"), max = num(obj(o, "level"), "maximum");
        var needs = new ArrayList<>(List.of(skill));
        var sources = new ArrayList<Source>();
        for (var v : array(o, "materials")) {
            JsonObject m = v.getAsJsonObject();
            String material = str(m, "item");
            needs.add(pool(num(m, "amount") + " × " + material.replaceFirst("^Refined ", "")));
            sources.add(source(material, "Material", NONE));
        }
        rows.add(new Entry(type + " " + level + "-" + max, Kind.RECIPE, Tier.NONE, type, level,
            icon(obj(obj(o, "sprites"), "default")), new Details(List.copyOf(needs), List.of(), List.of(),
            List.copyOf(sources), List.of(), List.of(), "", ""), skill, max, "", skill));
    }

    private void event(Feed feed, JsonObject o) {
        String name = str(o, "name"), type = feed == Feed.EVENTS ? "World event" : label(str(o, "type"));
        var needs = new ArrayList<String>();
        var notes = new ArrayList<String>();
        var sources = new ArrayList<Source>();
        if (o.has("difficulty")) notes.add(label(str(o, "difficulty")) + " · " + label(str(o, "length")));
        for (var r : array(o, "requirements")) {
            JsonObject req = r.getAsJsonObject();
            needs.add(label(str(req, "type")) + " " + str(req, "value"));
        }
        obj(o, "rewardPerLevel").entrySet().forEach(e -> {
            for (var reward : e.getValue().getAsJsonArray()) notes.add("Level " + e.getKey() + " · " + reward.getAsString());
        });
        for (var r : array(o, "rewards")) {
            String reward = str(r.getAsJsonObject(), "name");
            if (!notes.contains(reward)) notes.add(reward);
        }
        for (var v : array(o, "location")) sources.add(point(name, type, obj(v.getAsJsonObject(), "event")));
        if (!obj(o, "location").isEmpty()) sources.add(point(name, type, obj(o, "location")));
        String lore = str(o, "lore");
        for (var v : array(o, "lore")) lore += " " + v.getAsString();
        add(name, Kind.EVENT, type, num(o, "level"), needs, sources, notes, clean(lore));
    }

    private void named(Feed feed, String name, JsonObject o) {
        var notes = new ArrayList<String>();
        var sources = new ArrayList<Source>();
        if (feed == Feed.SETS) {
            obj(o, "bonuses").entrySet().forEach(e -> {
                JsonObject bonus = e.getValue().getAsJsonObject();
                var parts = new ArrayList<String>();
                obj(bonus, "minor").entrySet().forEach(s -> parts.add(label(s.getKey()) + " " + s.getValue().getAsString()));
                for (var v : array(bonus, "major")) parts.add(label(v.getAsString()));
                notes.add(e.getKey() + " pieces · " + String.join(", ", parts));
            });
        } else {
            JsonObject loc = obj(o, "location");
            JsonArray a = array(loc, "start"), b = array(loc, "end");
            if (a.size() >= 2 && b.size() >= 2) {
                int x0 = a.get(0).getAsInt(), z0 = a.get(1).getAsInt(), x1 = b.get(0).getAsInt(), z1 = b.get(1).getAsInt();
                sources.add(new Source(name, "Territory", (x0 + x1) / 2, 0, (z0 + z1) / 2, true));
                sources.add(new Source(name, "Corner", Math.min(x0, x1), 0, Math.min(z0, z1), true));
                sources.add(new Source(name, "Corner", Math.max(x0, x1), 0, Math.max(z0, z1), true));
            }
            for (var v : array(o, "links")) notes.add(v.getAsString());
        }
        add(name, Kind.TERRITORY, "", 0, List.of(), sources, notes, "");
    }
}
