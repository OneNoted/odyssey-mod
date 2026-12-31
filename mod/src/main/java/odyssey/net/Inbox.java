package odyssey.net;

import com.google.gson.JsonObject;
import odyssey.net.Wire.*;

final class Inbox {
    private long after;
    private final java.util.Set<String> warned = new java.util.HashSet<>();
    private final java.util.function.Consumer<String> warning;

    Inbox() { this(text -> System.getLogger(Inbox.class.getName()).log(System.Logger.Level.WARNING, text)); }
    Inbox(java.util.function.Consumer<String> warning) { this.warning = warning; }

    long after() { return after; }

    News read(String raw) {
        long seq = 0;
        Kind kind = null;
        try {
            Wire.size(raw, true);
            JsonObject data = Server.JSON.fromJson(raw, JsonObject.class);
            kind = Wire.kind(data, true);
            if (kind == null) return null;
            if (kind == Kind.CHAT) {
                seq = data.get("seq").getAsLong();
                if (seq <= after) return null;
            }
            News news = (News) Server.JSON.fromJson(data, kind.type);
            boolean valid = switch (news) {
                case Model.Access a -> a.state() != null && (!a.admitted() || a.person() != null)
                    && (a.grant() == null || a.grant().guild() != null);
                case Model.People p -> (p.set() != null || p.remove() != null) && (p.set() == null ||
                    p.set().stream().allMatch(person -> person.id() != null && person.name() != null));
                case Model.Moment m -> m.kind() != null;
                case Chat c -> c.id() != null && c.source() != null && (c.files() == null ||
                    c.files().stream().allMatch(file -> file.url() != null && file.name() != null));
                case Gone g -> g.id() != null;
                case Ack a -> a.id() != null && data.has("ok");
                case Notice n -> n.code() != null && n.text() != null;
                case Model.Me ignored -> data.size() > 1;
                case null -> true;
            };
            if (!valid) throw new IllegalArgumentException();
            return news;
        } catch (RuntimeException invalid) {
            String label = kind == null ? "server" : kind.key;
            if (warned.add(label)) warning.accept("Skipped an unreadable " + label + " frame");
            return null;
        } finally { after = Math.max(after, seq); }
    }
}
