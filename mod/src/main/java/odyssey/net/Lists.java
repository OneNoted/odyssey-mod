package odyssey.net;

import com.google.gson.annotations.SerializedName;
import java.util.List;

public final class Lists {
    public record Ping(String name, List<String> aliases) {
        public Ping { aliases = List.copyOf(aliases); }
    }
    public record Emoji(String id, String name, boolean animated) {}
    public record EmojiList(List<Emoji> emoji) {
        public EmojiList { emoji = List.copyOf(emoji); }
    }
    public record Style(List<Integer> colors, String art, String text, String sound, String effect, Integer width, Integer height) {
        public Style { if (colors != null) colors = List.copyOf(colors); }
    }
    public record Look(String id, String kind, String text, Integer price, boolean owned, Style style, long revision, Integer remaining, String ends_at, @SerializedName("new") boolean fresh) {}
    public record Section(String id, String label, int total, String next, List<String> items) {
        public Section { items = List.copyOf(items); }
    }
    public record Shop(Long coins, long revision, List<Section> sections, List<Look> items) {
        public Shop { sections = List.copyOf(sections); items = List.copyOf(items); }
    }
    public record Row(String id, String at, String text, long xp, long coins) {}
    public record History(List<Row> rows, boolean more) {
        public History { rows = List.copyOf(rows); }
    }
    public record Goal(long done, long goal) {}
    public record Event(String id, String text, String icon, String starts_at, String ends_at, int pay, int people, boolean joined, boolean individual, boolean must_join, Goal goal) {}
    public record Events(List<Event> events) {
        public Events { events = List.copyOf(events); }
    }

    public enum Page {
        SHOP("/api/v3/shop", Shop.class), HISTORY("/api/v3/history", History.class), EVENTS("/api/v3/events", Events.class),
        EMOJI("/api/v3/emoji", EmojiList.class), PINGS("/api/v1/guilds/pings", Ping[].class);
        final String path;
        final Class<?> type;
        Page(String path, Class<?> type) { this.path = path; this.type = type; }
        Object decode(String json) { return Server.JSON.fromJson(json, type); }
    }

    private Lists() {}
}
