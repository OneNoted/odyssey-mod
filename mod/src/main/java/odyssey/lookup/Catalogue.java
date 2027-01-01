package odyssey.lookup;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class Catalogue {
    public enum Kind { WEAPON, ARMOUR, ACCESSORY, INGREDIENT, MATERIAL, TOME, CHARM, TOOL, PLACE, TERRITORY, EVENT, RECIPE }
    public enum Tier { NONE, NORMAL, UNIQUE, RARE, SET, LEGENDARY, FABLED, MYTHIC, STAR0, STAR1, STAR2, STAR3 }
    public record Icon(String item, int model, String select, String skin) {}
    public record Stat(String name, int min, int max, boolean percent, boolean good) {}
    public record Source(String name, String type, int x, int y, int z, boolean placed, int reach) {
        public Source(String name, String type, int x, int y, int z, boolean placed) { this(name, type, x, y, z, placed, 0); }
    }
    public record Details(List<String> needs, List<Stat> base, List<Stat> stats, List<Source> sources,
                          List<String> notes, List<String> majors, String set, String lore) {}

    enum Feed {
        ITEMS("item/database?fullResult"), RECIPES("item/recipe/database?fullResult"), SETS("item/sets"),
        MARKERS("map/locations/markers"), TERRITORIES("guild/list/territory"), EVENTS("map/world-events"),
        CAMPS("map/camps"), RAIDS("map/raids"), TRIALS("map/time-trials"), NODES("map/gathering-nodes");

        final String path;
        Feed(String path) { this.path = path; }

        boolean matches(String key) {
            String route = path.replace("?fullResult", "");
            key = key.replace("?fullResult", "");
            return name().equalsIgnoreCase(key) || (this != RECIPES && key.equals(route.substring(route.lastIndexOf('/') + 1)))
                || key.equals(route) || key.endsWith("/" + route);
        }
    }

    record Entry(String name, Kind kind, Tier tier, String sub, int level, Icon icon, Details details, String key, int maximum, String emblem, String api) {
        Entry(String name, Kind kind, Tier tier, String sub, int level, Icon icon, Details details) {
            this(name, kind, tier, sub, level, icon, details, name, level, "", name);
        }
    }
    private final Map<Feed, List<Entry>> lists;
    private final Entry[] entries;
    private final Map<String, List<String>> bonuses = new HashMap<>();

    Catalogue(Map<Feed, List<Entry>> lists) {
        this.lists = Map.copyOf(lists);
        var all = new ArrayList<Entry>();
        for (Feed feed : Feed.values()) {
            var rows = lists.getOrDefault(feed, List.of());
            if (feed == Feed.SETS) {
                for (Entry row : rows) bonuses.put(row.name, row.details.notes);
            } else all.addAll(rows);
        }
        entries = all.toArray(Entry[]::new);
    }

    public static Catalogue parse(Map<String, byte[]> lists) {
        var parts = new EnumMap<Feed, List<Entry>>(Feed.class);
        lists.forEach((key, bytes) -> {
            for (Feed feed : Feed.values()) {
                if (feed.matches(key)) parts.put(feed, Wynn.parse(feed, bytes));
            }
        });
        return new Catalogue(parts);
    }

    public void write(OutputStream out) throws IOException { Cache.write(lists, out); }
    public static Catalogue read(InputStream in) throws IOException { return new Catalogue(Cache.read(in)); }
    public int size() { return entries.length; }
    public String name(int id) { return entries[id].name; }
    public Kind kind(int id) { return entries[id].kind; }
    public Tier tier(int id) { return entries[id].tier; }
    public String sub(int id) { return entries[id].sub; }
    public int level(int id) { return entries[id].level; }
    public Icon icon(int id) { return entries[id].icon; }
    public String emblem(int id) { return entries[id].emblem; }
    public String api(int id) { return entries[id].api; }
    boolean dated() {
        List<Entry> items = lists.getOrDefault(Feed.ITEMS, List.of());
        return items.stream().allMatch(entry -> entry.emblem.isEmpty()) || items.stream().flatMap(entry -> entry.details.sources().stream()).allMatch(source -> source.reach() == 0);
    }

    Entry entry(int id) { return entries[id]; }

    public Details details(int id) {
        Details d = entries[id].details;
        List<String> bonus = bonuses.get(d.set);
        if (bonus == null) return d;
        var notes = new ArrayList<>(d.notes);
        notes.addAll(bonus);
        return new Details(d.needs, d.base, d.stats, d.sources, List.copyOf(notes), d.majors, d.set, d.lore);
    }
}
