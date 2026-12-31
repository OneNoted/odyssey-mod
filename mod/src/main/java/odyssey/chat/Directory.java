package odyssey.chat;

import java.util.LinkedHashMap;
import odyssey.net.Model;

public final class Directory {
    private record Alias(String name, long time) {}
    private final LinkedHashMap<String, Alias> known = new LinkedHashMap<>();
    private final Model.Relay scope;

    public Directory(Model.Relay scope) { this.scope = java.util.Objects.requireNonNull(scope); }
    public boolean matches(Model.Relay relay) { return scope == relay; }

    public void learn(Guild line, long now) {
        if (line.visible().equals(line.username()) || !scope.roster().contains(line.username())) return;
        var last = recent(line.visible(), now);
        String name = last == null || line.username().equalsIgnoreCase(last.name) ? line.username() : null;
        known.putLast(line.visible(), new Alias(name, now));
        if (known.size() > 128) known.pollFirstEntry();
    }

    public String resolve(String visible, long now) {
        var entry = recent(visible, now);
        return entry == null ? null : entry.name;
    }

    private Alias recent(String visible, long now) {
        var entry = known.get(visible);
        return entry != null && now - entry.time < 600_000_000_000L ? entry : null;
    }
}
