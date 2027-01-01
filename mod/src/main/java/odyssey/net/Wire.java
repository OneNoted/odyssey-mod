package odyssey.net;

import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.List;
import odyssey.net.Model.*;

public sealed interface Wire {
    sealed interface News extends Wire permits Access, People, Me, Moment, Chat, Ack, Gone, Notice {}
    sealed interface Request extends Wire { String id(); }
    sealed interface Observed extends Request { long grant(); }
    record Hello(String mod, String minecraft, long after) implements Wire {}
    record Say(String id, String text, String reply_to) implements Request {
        public Say { body(text, 400); }
    }
    record Item(String kind, String encoded, String name, int color) {}
    record Line(String id, long grant, String author, String text, List<Item> items) implements Observed {
        public Line { body(text, 400); if (items != null) items = List.copyOf(items); }
    }
    record Event(String id, long grant, java.util.Map<String, Object> event, String actor) implements Observed {
        public Event { event = java.util.Map.copyOf(event); }
    }
    record Action(String id, String action, String slot, String item, String to, String card, String event, Long revision, Integer price, String kind) implements Request {
        public boolean report() { return "finish".equals(action); }
    }
    record Reply(String id, String from, String text, String author) {}
    record File(String url, String name, String type, long size, Integer width, Integer height) {}
    record Chat(long seq, String id, String source, String from, String account, String guild, String author, String text,
                String sent_at, Reply reply, Boolean ping, List<Item> items, List<File> files, String tag, String rank) implements News {
        public Chat {
            if (text == null || !text.isBlank() || files == null || files.isEmpty()) body(text, 4000);
            else if (text.length() > 4000) throw new IllegalArgumentException("Invalid attachment caption");
            if (items != null) items = List.copyOf(items);
            if (files != null) files = List.copyOf(files);
        }
    }
    record Ack(String id, boolean ok, Long seq, String image, String reason) implements News {}
    record Gone(String id) implements News {}
    record Notice(String code, String text, String link) implements News {}

    private static void body(String text, int limit) {
        if (text == null || text.isBlank() || text.codePointCount(0, text.length()) > limit) throw new IllegalArgumentException("Invalid chat body");
    }

    enum Kind {
        HELLO(Hello.class), SAY(Say.class), LINE(Line.class), EVENT(Event.class), DO(Action.class),
        ACCESS(Access.class), PEOPLE(People.class), CHAT(Chat.class), GONE(Gone.class), ACK(Ack.class),
        ME(Me.class), MOMENT(Moment.class), NOTICE(Notice.class);

        final Class<? extends Wire> type;
        final String key;
        Kind(Class<? extends Wire> type) { this.type = type; key = name().toLowerCase(java.util.Locale.ROOT); }
    }

    static Wire read(String raw, boolean server) {
        size(raw, server);
        return decode(Server.JSON.fromJson(raw, JsonObject.class), server);
    }

    static Kind kind(JsonObject obj, boolean server) {
        String key = obj.get("type").getAsString();
        for (Kind kind : Kind.values()) if (kind.key.equals(key) && News.class.isAssignableFrom(kind.type) == server) return kind;
        return null;
    }

    static Wire decode(JsonObject obj, boolean server) {
        Kind kind = kind(obj, server);
        return kind == null ? null : Server.JSON.fromJson(obj, kind.type);
    }

    static void size(String raw, boolean server) {
        if (raw.getBytes(StandardCharsets.UTF_8).length > (server ? 65536 : 8192)) throw new IllegalArgumentException("Frame too large");
    }

    default String write() {
        for (Kind kind : Kind.values()) if (getClass() == kind.type) {
            JsonObject obj = Server.JSON.toJsonTree(this).getAsJsonObject();
            obj.addProperty("type", kind.key);
            if (this instanceof Me) for (String field : obj.has("cards") ? List.of("level", "coins") : List.of("level", "quests", "coins")) if (!obj.has(field)) obj.add(field, JsonNull.INSTANCE);
            if (this instanceof Action a && "wear".equals(a.action) && a.item == null) obj.add("item", JsonNull.INSTANCE);
            if (this instanceof People && obj.has("set")) for (var entry : obj.getAsJsonArray("set")) {
                JsonObject person = entry.getAsJsonObject();
                if (!person.has("role")) person.add("role", JsonNull.INSTANCE);
                if (!person.has("level")) person.add("level", JsonNull.INSTANCE);
            }
            String raw = obj.toString();
            size(raw, this instanceof News);
            return raw;
        }
        throw new IllegalStateException();
    }

    static void preview(String examples) {
        Model.reset();
        for (var example : JsonParser.parseString(examples).getAsJsonObject().getAsJsonArray("server")) {
            News news = (News) read(example.toString(), true);
            if (news instanceof Access access && !"member".equals(access.state())) continue;
            if (news instanceof Me && Model.current().me() != null) continue;
            if (news != null) Model.accept(news);
        }
    }
}
