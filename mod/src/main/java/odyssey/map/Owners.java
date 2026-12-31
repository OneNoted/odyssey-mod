package odyssey.map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import odyssey.ui.Color;
import odyssey.ui.Theme;
import odyssey.ui.Thing;

public record Owners(List<Guild> guilds, Map<String, Hold> holds) {
    public record Guild(String id, String name, String prefix, int color) {
        int shown() { return Theme.readable(0xFF000000 | color, 0xFF0A0A18); }
        int written() { return Color.mix(shown(), Theme.WHITE, .5); }
    }

    public record Hold(int guild, long since, boolean hq, int treasury, int defences, List<Integer> production, List<Integer> base, List<Integer> stored, List<Integer> limit) {
        private Hold drawn() { return new Hold(guild, since, hq, treasury, defences, production, base, List.of(), List.of()); }

        // https://wynncraft.wiki.gg/wiki/Guild_War
        long safe(long now) { return Math.clamp(since + SAFE - now, 0, SAFE); }

        List<Thing> things() {
            List<Thing> out = new ArrayList<>();
            for (Resource one : Resource.values()) {
                boolean emerald = one == Resource.EMERALD, makes = !emerald && of(production, one) > 0, twice = (emerald || makes) && of(base, one) >= one.twice;
                if (makes || twice) out.add(one.thing);
                if (makes && twice) out.add(one.thing);
            }
            return out;
        }

        int made(Resource one) { return of(production, one); }
        int stored(Resource one) { return of(stored, one); }
        int limit(Resource one) { return of(limit, one); }
        private static int of(List<Integer> all, Resource one) { return all.isEmpty() ? 0 : all.get(one.ordinal()); }
    }

    enum Resource {
        EMERALD(Thing.EMERALD, 18000, 0xFF35D15F), ORE(Thing.ORE, 7200, 0xFFE6E9F2), WOOD(Thing.WOOD, 7200, 0xFFD98A3D),
        FISH(Thing.FISH, 7200, 0xFF3FB4FF), CROP(Thing.CROP, 7200, 0xFFF5D033);

        final Thing thing;
        final int twice, color;

        Resource(Thing thing, int twice, int color) {
            this.thing = thing;
            this.twice = twice;
            this.color = color;
        }
    }

    static final int SAFE = 600, UNKNOWN = -1, MIXED = 0xFFC77DFF;
    static final int[] HEAT = {0xFF4E86FF, 0xFF2FC4C0, 0xFFF2D43A, 0xFFFF8F2E, 0xFFFF4545};
    private static final Hold FREE = new Hold(UNKNOWN, 0, false, UNKNOWN, UNKNOWN, List.of(), List.of(), List.of(), List.of());
    public static final Owners NONE = new Owners(List.of(), Map.of());

    public static Owners read(String text) {
        List<Guild> guilds = new ArrayList<>();
        Map<String, Hold> holds = new HashMap<>();
        JsonObject all = JsonParser.parseString(text).getAsJsonObject();
        for (JsonElement one : all.getAsJsonArray("guilds")) {
            JsonObject guild = one.getAsJsonObject();
            int color = guild.get("color").isJsonNull() ? 0x8894A7 : guild.get("color").getAsInt() & 0xFFFFFF;
            guilds.add(new Guild(guild.get("id").getAsString(), guild.get("name").getAsString(), guild.get("prefix").getAsString(), color));
        }
        for (JsonElement one : all.getAsJsonArray("territories")) {
            JsonObject land = one.getAsJsonObject();
            int guild = number(land, "guild");
            if (guild >= guilds.size()) throw new IllegalArgumentException("Unknown guild " + guild);
            long since = land.get("since").isJsonNull() ? 0 : land.get("since").getAsLong();
            holds.put(land.get("name").getAsString(), new Hold(guild, since, land.get("hq").getAsBoolean(), number(land, "treasury"), number(land, "defences"),
                numbers(land, "production"), numbers(land, "base"), numbers(land, "stored"), numbers(land, "limit")));
        }
        return new Owners(List.copyOf(guilds), Map.copyOf(holds));
    }

    private static int number(JsonObject from, String key) {
        JsonElement value = from.get(key);
        return value == null || value.isJsonNull() ? UNKNOWN : value.getAsInt();
    }

    private static List<Integer> numbers(JsonObject from, String key) {
        JsonElement all = from.get(key);
        if (all == null || all.isJsonNull() || all.getAsJsonArray().size() != Resource.values().length) return List.of();
        return all.getAsJsonArray().asList().stream().map(JsonElement::getAsInt).toList();
    }

    public Hold of(String territory) { return holds.getOrDefault(territory, FREE); }
    public Guild owner(String territory) { return guild(territory) < 0 ? null : guilds.get(guild(territory)); }

    int guild(String territory) { return of(territory).guild; }

    int index(String id) { return IntStream.range(0, guilds.size()).filter(i -> guilds.get(i).id.equalsIgnoreCase(id)).findFirst().orElse(Integer.MIN_VALUE); }

    long next(long now) { return holds.values().stream().mapToLong(hold -> hold.safe(now)).filter(safe -> safe > 0).min().orElse(Long.MAX_VALUE - now) + now; }

    int count(Guild guild) {
        int index = guilds.indexOf(guild);
        return (int) holds.values().stream().filter(hold -> hold.guild == index).count();
    }

    boolean looksLike(Owners other) {
        return guilds.equals(other.guilds) && holds.keySet().equals(other.holds.keySet())
            && holds.entrySet().stream().allMatch(one -> one.getValue().drawn().equals(other.holds.get(one.getKey()).drawn()));
    }

    static int resource(Hold hold) {
        int out = 0;
        for (Resource one : Resource.values()) {
            if (one == Resource.EMERALD || hold.made(one) == 0) continue;
            out = out == 0 ? one.color : MIXED;
        }
        return out;
    }

    static String amount(int many) { return many < 10_000 ? "%,d".formatted(many) : many / 1000 + "k"; }
    static String time(long seconds) { return "%d:%02d".formatted(seconds / 60, seconds % 60); }

    public static String ago(long since, long now) {
        long minutes = Math.max(0, now - since) / 60;
        return minutes < 1 ? "just now" : minutes < 60 ? minutes + " min" : minutes < 48 * 60 ? minutes / 60 + " h" : minutes / 1440 + " days";
    }
}
