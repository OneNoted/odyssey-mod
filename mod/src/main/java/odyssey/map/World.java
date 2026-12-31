package odyssey.map;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import odyssey.lookup.Catalogue;
import odyssey.lookup.Catalogue.Kind;
import odyssey.lookup.Catalogue.Source;
import odyssey.ui.Thing;

public final class World {
    public enum Layer {
        GUILDS("Guilds", Thing.GUILD, 0), RAIDS("Raids", Thing.RAID, -31), DUNGEONS("Dungeons", Thing.DUNGEON, -3.5),
        TRAVEL("Travel", Thing.TRAVEL, -3), BOSSES("Bosses", Thing.ALTAR, -2.5), EVENTS("Events", Thing.EVENT, -2), QUESTS("Quests", Thing.QUEST, -1.5),
        CAVES("Caves", Thing.CAVE, -1), TOWN("Town", Thing.POTION, -1), GATHERING("Gathering", Thing.ORE, 0);

        public final String label, key;
        public final Thing thing;
        final double from;

        Layer(String label, Thing thing, double from) {
            this.label = label;
            key = "layer " + label;
            this.thing = thing;
            this.from = from;
        }

        static Layer of(Kind kind, String sub) {
            if (kind == Kind.EVENT) return sub.equals("Raid") ? RAIDS : EVENTS;
            if (kind != Kind.PLACE) return null;
            return switch (sub) {
                case "Mob", "Miniboss", "Tnt", "Painting", "Content grind spot" -> null;
                case "Gathering" -> GATHERING;
                case "Raid", "Content raid" -> RAIDS;
                case "Dungeon", "Content dungeon", "Content corrupted dungeon" -> DUNGEONS;
                case "Altar", "Content boss altar" -> BOSSES;
                case "Content cave" -> CAVES;
                case "Lootrun" -> EVENTS;
                case "Special fast travel", "Special housing air balloon", "Special seaskipper fast travel", "Special light realm",
                    "Special roots of corruption" -> TRAVEL;
                default -> sub.startsWith("Merchant") || sub.startsWith("Npc") || sub.startsWith("Profession") || sub.endsWith("erchant") ? TOWN : QUESTS;
            };
        }
    }

    public record Land(int id, String name, List<String> lines, int x0, int z0, int x1, int z1, List<String> links) {
        int x() { return (x0 + x1) / 2; }
        int z() { return (z0 + z1) / 2; }
        boolean holds(double x, double z) { return x >= x0 && x < x1 && z >= z0 && z < z1; }
        int away(Land o) { return Math.max(Math.max(x0 - o.x1, o.x0 - x1), Math.max(z0 - o.z1, o.z0 - z1)); }
        double away(double x, double z) { return Math.hypot(Math.max(0, Math.max(x0 - x, x - x1)), Math.max(0, Math.max(z0 - z, z - z1))); }

        static List<String> lines(String name) {
            int best = -1;
            for (int at = name.indexOf(' '); at >= 0; at = name.indexOf(' ', at + 1)) if (Math.abs(2 * at - name.length()) < Math.abs(2 * best - name.length())) best = at;
            return name.length() < 12 || best < 0 ? List.of(name) : List.of(name.substring(0, best), name.substring(best + 1));
        }
    }

    Spot nearest(Layer layer, double x, double z) {
        Spot near = null;
        double least = Double.MAX_VALUE;
        for (Spot spot : spots) if (spot.layer() == layer) {
            double away = Math.hypot(spot.x() - x, spot.z() - z);
            if (away >= least) continue;
            least = away;
            near = spot;
        }
        return near;
    }

    public Thing thing(Spot spot) {
        if (spot.layer == Layer.GATHERING) return resources.getOrDefault(spot.name, Thing.ORE);
        if (spot.name.equals("Item Upgrader")) return Thing.UPGRADER;
        String kind = spot.sub.substring(spot.sub.indexOf(' ') + 1).toLowerCase(Locale.ROOT);
        Thing known = KINDS.containsKey(kind) ? KINDS.get(kind) : Thing.named(kind, null);
        return known != null ? known : spot.layer == Layer.TOWN ? Thing.STALL : spot.layer.thing;
    }

    private void trade(String material, String trade) {
        Thing thing = TRADES.get(trade);
        int end = material.indexOf(' ');
        if (thing != null && end > 0) resources.merge(material.substring(0, end), thing, (a, b) -> a == b ? a : Thing.ORE);
    }

    public record Spot(int id, String name, String sub, Layer layer, int x, int y, int z) {}
    record Trail(int x0, int z0, int x1, int z1) {}

    private static final int SAME = 40;
    final List<Land> lands = new ArrayList<>();
    final List<Spot> spots = new ArrayList<>();
    private static final Map<String, Thing> TRADES = Map.of("Mining", Thing.ORE, "Woodcutting", Thing.WOOD, "Farming", Thing.CROP, "Fishing", Thing.FISH);
    private static final Map<String, Thing> KINDS = Map.ofEntries(Map.entry("corrupted dungeon", Thing.CORRUPTED), Map.entry("ultimate discovery", Thing.DISCOVERY),
        Map.entry("housing air balloon", Thing.HOUSING), Map.entry("seaskipper fast travel", Thing.SHIP), Map.entry("rune", Thing.SHRINE),
        Map.entry("light realm", Thing.PORTAL), Map.entry("roots of corruption", Thing.PORTAL), Map.entry("accessory", Thing.RING),
        Map.entry("horse", Thing.MOUNT), Map.entry("key forge", Thing.KEY), Map.entry("blacksmith", Thing.SMITH), Map.entry("guild master", Thing.GUILD),
        Map.entry("item identifier", Thing.IDENTIFIER), Map.entry("trade market", Thing.MARKET), Map.entry("trading market", Thing.MARKET));
    private final Map<String, Thing> resources = new HashMap<>();
    final Map<String, Land> named = new HashMap<>();
    final List<Trail> trails = new ArrayList<>();
    int minX = Terrain.LEFT, minZ = Terrain.TOP, maxX = 2048, maxZ = 0;

    World(Catalogue all) {
        Map<String, List<Spot>> seen = new HashMap<>();
        for (int id = 0; all != null && id < all.size(); id++) {
            Kind kind = all.kind(id);
            if (kind == Kind.MATERIAL) trade(all.name(id), all.sub(id));
            if (kind != Kind.TERRITORY && kind != Kind.PLACE && kind != Kind.EVENT) continue;
            List<Source> sources = all.details(id).sources();
            if (kind == Kind.TERRITORY) {
                if (sources.size() < 3) continue;
                Source from = sources.get(1), to = sources.get(2);
                Land land = new Land(id, all.name(id), Land.lines(all.name(id)), Math.min(from.x(), to.x()), Math.min(from.z(), to.z()),
                    Math.max(from.x(), to.x()), Math.max(from.z(), to.z()), all.details(id).notes());
                lands.add(land);
                named.put(land.name, land);
                continue;
            }
            Layer layer = Layer.of(kind, all.sub(id));
            if (layer == null) continue;
            for (Source at : sources) {
                if (!at.placed()) continue;
                List<Spot> twins = seen.computeIfAbsent(layer + at.name(), key -> new ArrayList<>());
                boolean known = false;
                for (Spot twin : twins) known |= Math.abs(twin.x - at.x()) < SAME && Math.abs(twin.z - at.z()) < SAME;
                if (known) continue;
                Spot spot = new Spot(id, all.name(id), all.sub(id), layer, at.x(), at.y(), at.z());
                twins.add(spot);
                spots.add(spot);
            }
        }
        spots.sort(Comparator.comparing(Spot::layer));
        lands.sort(Comparator.comparingLong(land -> -(long) (land.x1 - land.x0) * (land.z1 - land.z0)));
        for (Land land : lands) {
            minX = Math.min(minX, land.x0);
            minZ = Math.min(minZ, land.z0);
            maxX = Math.max(maxX, land.x1);
            maxZ = Math.max(maxZ, land.z1);
            for (String link : land.links) {
                Land other = named.get(link);
                if (other != null && link.compareTo(land.name) > 0) trail(land, other);
            }
        }
        spots.removeIf(spot -> spot.x < minX || spot.x > maxX || spot.z < minZ || spot.z > maxZ);
    }

    private void trail(Land a, Land b) {
        double dx = b.x() - a.x(), dz = b.z() - a.z(), from = edge(a, dx, dz), to = 1 - edge(b, dx, dz);
        if (to - from <= 0) return;
        trails.add(new Trail((int) Math.round(a.x() + dx * from), (int) Math.round(a.z() + dz * from),
            (int) Math.round(a.x() + dx * to), (int) Math.round(a.z() + dz * to)));
    }

    private static double edge(Land land, double dx, double dz) {
        return Math.min(dx == 0 ? 1 : (land.x1 - land.x0) / 2.0 / Math.abs(dx), dz == 0 ? 1 : (land.z1 - land.z0) / 2.0 / Math.abs(dz));
    }

    boolean holds(double x, double z) { return x >= minX && x < maxX && z >= minZ && z < maxZ; }

    Land land(double x, double z) {
        Land best = null;
        for (int i = 0; i < lands.size(); i++) if (lands.get(i).holds(x, z)) best = lands.get(i);
        return best;
    }

    List<Land> route(Land from, Owners owners) {
        int guild = owners.guild(from.name);
        Map<Land, Land> back = new HashMap<>(Map.of(from, from));
        ArrayDeque<Land> open = new ArrayDeque<>(guild < 0 ? List.of() : List.of(from));
        while (!open.isEmpty()) {
            Land at = open.poll();
            if (owners.of(at.name).hq()) {
                List<Land> way = new ArrayList<>(List.of(at));
                while (way.getLast() != from) way.add(back.get(way.getLast()));
                return way.reversed();
            }
            for (String link : at.links) {
                Land next = named.get(link);
                if (next != null && owners.guild(link) == guild && back.putIfAbsent(next, at) == null) open.add(next);
            }
        }
        return List.of();
    }

    public String near(double x, double z) {
        Land best = null;
        for (Land land : lands) if (best == null || land.away(x, z) < best.away(x, z)) best = land;
        return best == null ? "" : best.name;
    }
}
