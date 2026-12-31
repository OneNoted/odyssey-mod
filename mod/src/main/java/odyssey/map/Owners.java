package odyssey.map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public record Owners(List<Guild> guilds, Map<String, Hold> holds) {
    public record Guild(String id, String name, String prefix, int color) {}
    public record Hold(int guild, long since, boolean hq) {}

    public static final Owners NONE = new Owners(List.of(), Map.of());

    public static Owners read(String text) {
        List<Guild> guilds = new ArrayList<>();
        Map<String, Hold> holds = new HashMap<>();
        JsonObject all = JsonParser.parseString(text).getAsJsonObject();
        for (JsonElement one : all.getAsJsonArray("guilds")) {
            JsonObject guild = one.getAsJsonObject();
            guilds.add(new Guild(guild.get("id").getAsString(), guild.get("name").getAsString(), guild.get("prefix").getAsString(), guild.get("color").isJsonNull() ? 0x8894A7 : guild.get("color").getAsInt() & 0xFFFFFF));
        }
        for (JsonElement one : all.getAsJsonArray("territories")) {
            JsonObject land = one.getAsJsonObject();
            JsonElement guild = land.get("guild"), since = land.get("since");
            int index = guild.isJsonNull() ? -1 : guild.getAsInt();
            if (index >= guilds.size()) throw new IllegalArgumentException("Unknown guild " + index);
            holds.put(land.get("name").getAsString(), new Hold(index, since.isJsonNull() ? 0 : since.getAsLong(), land.get("hq").getAsBoolean()));
        }
        return new Owners(List.copyOf(guilds), Map.copyOf(holds));
    }

    public Hold of(String territory) { return holds.get(territory); }
    public Guild owner(String territory) {
        int guild = guild(territory);
        return guild < 0 ? null : guilds.get(guild);
    }

    public static String ago(long since, long now) {
        long minutes = Math.max(0, now - since) / 60;
        return minutes < 1 ? "just now" : minutes < 60 ? minutes + " min" : minutes < 48 * 60 ? minutes / 60 + " h" : minutes / 1440 + " days";
    }

    int index(String id) {
        for (int i = 0; i < guilds.size(); i++) if (guilds.get(i).id().equalsIgnoreCase(id)) return i;
        return Integer.MIN_VALUE;
    }

    int guild(String territory) {
        Hold hold = holds.get(territory);
        return hold == null || hold.guild < 0 || hold.guild >= guilds.size() ? -1 : hold.guild;
    }
}
